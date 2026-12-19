package net.natural.motionblur;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.framegraph.FramePass;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import com.mojang.blaze3d.resource.RenderTargetDescriptor;
import com.mojang.blaze3d.resource.ResourceHandle;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.natural.motionblur.config.ConfigEntries;
import net.natural.motionblur.config.ConfigManager;
import org.joml.Matrix4f;
import org.joml.Vector3d;

import java.util.OptionalInt;

/**
 * Renders the velocity based motion blur through the Blaze3D frame graph.
 * The pass only uses back end neutral APIs, so it runs on the OpenGL backend and on VulkanMod alike.
 */
public final class MotionBlurRenderer {
    private static final int BASE_SAMPLE_COUNT = 100;
    private static final int MAX_SAMPLE_COUNT = 400;
    private static final float HISTORY_RESET_SECONDS = 0.25f;
    private static final int CONFIG_UBO_SIZE = ((new Std140SizeCalculator()
            .putMat4f()
            .putMat4f()
            .putMat4f()
            .putMat4f()
            .putVec4()
            .putVec2()
            .putFloat()
            .putInt()
            .putInt()
            .putInt()
            .putInt()
            .putInt()
            .get() + 15) / 16) * 16;

    private static final Matrix4f prevModelView = new Matrix4f();
    private static final Matrix4f prevProjection = new Matrix4f();
    private static final Vector3d prevCameraPos = new Vector3d();

    private static final CrossFrameResourcePool resourcePool = new CrossFrameResourcePool(3);

    private static RenderPipeline blurPipeline;
    private static RenderPipeline blitPipeline;
    private static MappableRingBuffer configBuffer;

    private static long lastFrameNanos;
    private static boolean historyValid;
    private static float currentFps;
    private static int lastWidth;
    private static int lastHeight;

    private MotionBlurRenderer() {
    }

    public static void onWorldRendered(GameRenderer gameRenderer) {
        Minecraft client = Minecraft.getInstance();
        CameraRenderState camera = gameRenderer.getGameRenderState().levelRenderState.cameraRenderState;
        RenderTarget mainTarget = client.getMainRenderTarget();
        long now = System.nanoTime();
        float deltaSeconds = lastFrameNanos == 0L ? 0.0f : (now - lastFrameNanos) / 1_000_000_000.0f;
        if (deltaSeconds > 0.0f && deltaSeconds < 1.0f) {
            currentFps = 1.0f / deltaSeconds;
        } else {
            currentFps = 0.0f;
        }

        // History is dropped after long pauses and resizes, which would otherwise read as camera motion
        boolean historyBroken = !historyValid
                || !camera.initialized
                || deltaSeconds <= 0.0f
                || deltaSeconds > HISTORY_RESET_SECONDS
                || mainTarget.width != lastWidth
                || mainTarget.height != lastHeight;

        ConfigEntries config = ConfigManager.getConfig();
        if (!historyBroken && shouldRenderMotionBlur(client, config)) {
            applyMotionBlur(client, mainTarget, camera, config);
        }

        copyCameraState(camera, prevModelView, prevProjection, prevCameraPos);
        historyValid = camera.initialized;
        lastFrameNanos = now;
        lastWidth = mainTarget.width;
        lastHeight = mainTarget.height;
    }

    private static boolean shouldRenderMotionBlur(Minecraft client, ConfigEntries config) {
        if (config.motionBlurStrength == 0.0F || !config.enabled) {
            return false;
        }
        return client.options.getCameraType().isFirstPerson() || config.renderF5;
    }

    private static void applyMotionBlur(Minecraft client, RenderTarget mainTarget, CameraRenderState camera, ConfigEntries config) {
        MonitorInfoProvider.updateDisplayInfo();
        int displayRefreshRate = MonitorInfoProvider.getRefreshRate();

        // Scale blur with FPS over the refresh rate so the trail keeps its duration above the display rate
        float scaledStrength = config.motionBlurStrength;
        int sampleAmount = BASE_SAMPLE_COUNT;
        if (config.refreshRateScaling) {
            float fpsOverRefresh = (displayRefreshRate > 0) ? currentFps / displayRefreshRate : 1.0f;
            if (fpsOverRefresh < 1.0f) {
                fpsOverRefresh = 1.0f;
            }
            scaledStrength = config.motionBlurStrength * fpsOverRefresh;
            sampleAmount = (int) Math.min(MAX_SAMPLE_COUNT, BASE_SAMPLE_COUNT * fpsOverRefresh);
        }

        renderBlur(mainTarget, camera, scaledStrength, sampleAmount, config.blurAlgorithm.ordinal(), config.depthBlur);
    }

    private static void copyCameraState(CameraRenderState camera, Matrix4f modelView, Matrix4f projection, Vector3d cameraPos) {
        modelView.set(camera.viewRotationMatrix);
        projection.set(camera.projectionMatrix);
        cameraPos.set(camera.pos.x, camera.pos.y, camera.pos.z);
    }

    private static void ensureResources() {
        if (blurPipeline != null) {
            return;
        }
        blurPipeline = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                .withLocation(NaturalMotionBlurMod.createIdentifier("pipeline/motion_blur"))
                .withVertexShader("core/screenquad")
                .withFragmentShader(NaturalMotionBlurMod.createIdentifier("motion_blur"))
                .withSampler("InSampler")
                .withSampler("DepthSampler")
                .withUniform("MotionBlurConfig", UniformType.UNIFORM_BUFFER)
                .build();
        blitPipeline = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                .withLocation(NaturalMotionBlurMod.createIdentifier("pipeline/blit"))
                .withVertexShader("core/screenquad")
                .withFragmentShader(NaturalMotionBlurMod.createIdentifier("blit"))
                .withSampler("InSampler")
                .build();
        configBuffer = new MappableRingBuffer(() -> "Vulkan Natural Motion Blur config",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, CONFIG_UBO_SIZE);
    }

    private static void renderBlur(RenderTarget mainTarget, CameraRenderState camera, float strength, int samples,
                                   int algorithm, boolean useDepth) {
        int width = mainTarget.width;
        int height = mainTarget.height;
        if (width <= 0 || height <= 0) {
            return;
        }
        ensureResources();

        // Matrices are snapshotted here because the pass runs later in the frame
        Matrix4f modelView = new Matrix4f(camera.viewRotationMatrix);
        Matrix4f projection = new Matrix4f(camera.projectionMatrix);
        Matrix4f projInverse = new Matrix4f(projection).invert();
        Matrix4f mvInverse = new Matrix4f(modelView).invert();
        float deltaX = (float) (camera.pos.x - prevCameraPos.x);
        float deltaY = (float) (camera.pos.y - prevCameraPos.y);
        float deltaZ = (float) (camera.pos.z - prevCameraPos.z);
        // VulkanMod uses zero to one clip depth and a top left texture origin, OpenGL uses neither
        int zeroToOneDepth = RenderSystem.getDevice().isZZeroToOne() ? 1 : 0;
        int flipTextureY = zeroToOneDepth;

        // VulkanMod only exposes the live main depth texture, its cached view can be null or stale
        GpuTexture depthTexture = mainTarget.getDepthTexture();
        GpuTextureView depthView = depthTexture != null ? RenderSystem.getDevice().createTextureView(depthTexture) : null;

        FrameGraphBuilder frame = new FrameGraphBuilder();
        ResourceHandle<RenderTarget> mainHandle = frame.importExternal("main", mainTarget);
        ResourceHandle<RenderTarget> swapHandle = frame.createInternal("naturalmotionblur:swap",
                new RenderTargetDescriptor(width, height, false, 0));

        FramePass blurPass = frame.addPass("naturalmotionblur:blur");
        blurPass.reads(mainHandle);
        ResourceHandle<RenderTarget> swapOut = blurPass.readsAndWrites(swapHandle);
        blurPass.executes(() -> {
            RenderTarget output = swapOut.get();
            GpuBuffer uniforms = configBuffer.currentBuffer();
            writeUniforms(uniforms, prevModelView, prevProjection, projInverse, mvInverse, deltaX, deltaY, deltaZ,
                    width, height, strength, samples, algorithm, useDepth, zeroToOneDepth, flipTextureY);

            GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                    () -> "Vulkan Natural Motion Blur / blur", output.getColorTextureView(), OptionalInt.empty())) {
                pass.setPipeline(blurPipeline);
                pass.setUniform("MotionBlurConfig", uniforms);
                pass.bindTexture("InSampler", mainTarget.getColorTextureView(), linear);
                pass.bindTexture("DepthSampler", depthView, nearest);
                pass.draw(0, 3);
            }
            configBuffer.rotate();
        });

        FramePass blitPass = frame.addPass("naturalmotionblur:blit");
        blitPass.reads(swapOut);
        ResourceHandle<RenderTarget> mainOut = blitPass.readsAndWrites(mainHandle);
        blitPass.executes(() -> {
            RenderTarget output = mainOut.get();
            GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                    () -> "Vulkan Natural Motion Blur / blit", output.getColorTextureView(), OptionalInt.empty())) {
                pass.setPipeline(blitPipeline);
                pass.bindTexture("InSampler", swapOut.get().getColorTextureView(), nearest);
                pass.draw(0, 3);
            }
        });

        try {
            frame.execute(resourcePool);
        } finally {
            resourcePool.endFrame();
            if (depthView != null) {
                depthView.close();
            }
        }
    }

    private static void writeUniforms(GpuBuffer buffer, Matrix4f prevModelView, Matrix4f prevProjection,
                                      Matrix4f projInverse, Matrix4f mvInverse, float deltaX, float deltaY,
                                      float deltaZ, int width, int height, float strength, int samples,
                                      int algorithm, boolean useDepth, int zeroToOneDepth, int flipTextureY) {
        try (GpuBuffer.MappedView view = RenderSystem.getDevice().createCommandEncoder().mapBuffer(buffer, false, true)) {
            Std140Builder builder = Std140Builder.intoBuffer(view.data());
            builder.putMat4f(prevModelView)
                    .putMat4f(prevProjection)
                    .putMat4f(projInverse)
                    .putMat4f(mvInverse)
                    .putVec4(deltaX, deltaY, deltaZ, 0.0F)
                    .putVec2(width, height)
                    .putFloat(strength)
                    .putInt(samples)
                    .putInt(algorithm)
                    .putInt(useDepth ? 1 : 0)
                    .putInt(zeroToOneDepth)
                    .putInt(flipTextureY);
        }
    }
}
