<p align="center">
    <img src="https://raw.githubusercontent.com/bismicc/vulkan-natural-motion-blur/87f2ca89e90dfecae80372c356126e9d1030e4ec/docs/blur%20icon%20320px.png" alt="Vulkan Natural Motion Blur" />

# Vulkan Natural Motion Blur
</p>

A fork of Natural Motion Blur 1.4.5 for Minecraft 26.1. It replaces the velocity based OpenGL post chains with backend-neutral Blaze3D frame-graph passes, so the blur works with both VulkanMod and the default OpenGL renderer.

This mod aims to mimic the way human vision motion blur works by blending frames together, reducing stroboscopic effects and making motion appear more fluent.

It is highly recommended to use the default strength value together with a framerate limit that matches your monitor's refresh rate. Best results are achieved by using V-sync.

This mod is **not** compatible with Iris shaders.

The config GUI can be accessed via these commands: ```/motionblur``` ```/mb```
You can also use ```/motionblur <strength>``` or ```/mb <strength>``` to set the strength of the blur directly.

## Requirements and Compatibility

- Minecraft 26.1 to 26.1.2 (built against 26.1.2)
- Fabric Loader 0.18.4 or newer (built with 0.20.1)
- Fabric API
- Yet Another Config Lib (YACL)
- Java 25
- Optional: ModMenu
- Optional: VulkanMod 0.6.8 or newer on Minecraft 26.1.x (tested with VulkanMod 0.6.8+26.1.2)

Velocity based blur runs through the Blaze3D frame graph instead of OpenGL post chains, so it works on the OpenGL backend and on VulkanMod. The shader adapts to the active GPU backend. On VulkanMod it uses zero-to-one clip depth and a top-left texture origin; on OpenGL it uses the standard OpenGL clip depth range and texture coordinates. The depth input is sampled from the main render target's live depth texture, because VulkanMod does not expose a usable cached main depth view.

Frame Blending, the temporal half of Hybrid Blending, Accumulation MAX and Accumulation MIX still use OpenGL post-processing and are only available on the OpenGL backend. On VulkanMod these algorithms fall back to Velocity Based blur. The OBS Spout recording output uses OpenGL post-processing and OpenGL texture access, so it is disabled on VulkanMod.

![thumbnail](https://raw.githubusercontent.com/bismicc/vulkan-natural-motion-blur/87f2ca89e90dfecae80372c356126e9d1030e4ec/docs/blur%20thumbnail.png)

## Feature List

- Velocity based motion blur that uses camera rotation, movement and depth information
- Blur Profile: Uniform and Weighted sampling
- Blur Algorithm: Velocity Based, Frame Blending, Hybrid Blending, Accumulation MAX and Accumulation MIX (temporal algorithms are OpenGL only)
- Refresh Rate Scaling, adjusts blur strength based on FPS relative to the display refresh rate
- Motion Blur Strength slider, `/motionblur <strength>` and `/mb <strength>`
- Motion Blur toggle option and keybind in the Miscellaneous controls category
- YACL config screen with optional ModMenu integration
- OBS Spout recording output on Windows (OpenGL only)
- Works with the vanilla OpenGL renderer and with VulkanMod

## Relationship to Natural Motion Blur

This fork is based on Natural Motion Blur 1.4.5 and its upstream 26.1 branch.

- The `velocity_pre`, `velocity_post` and `velocity_f5` post chains were replaced with `VelocityBlurRenderer`, a Blaze3D frame-graph renderer that keeps the upstream shader math, blur profiles and camera blur cancellation.
- The build, YACL and ModMenu config screen, keybind, commands, FPS and camera helpers, temporal blur modes and recording output from 1.4.5 are kept.
- Upstream's own 26.1 branch declares itself incompatible with VulkanMod (`breaks: vulkanmod`); this fork removes that restriction and adds VulkanMod support.

## Motionblur Example

The images and video below are from the original Natural Motion Blur mod.

![example1](https://raw.githubusercontent.com/bismicc/vulkan-natural-motion-blur/87f2ca89e90dfecae80372c356126e9d1030e4ec/docs/blur%20example.png)

[Video Example](https://www.youtube.com/watch?v=Dxp989uGeBQ)

_Original mod made by Pasi with the help of IMS, What42Pizza and Romain H._
