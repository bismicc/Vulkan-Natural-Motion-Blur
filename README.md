<p align="center">
    <img src="https://raw.githubusercontent.com/bismicc/vulkan-natural-motion-blur/87f2ca89e90dfecae80372c356126e9d1030e4ec/docs/blur%20icon%20320px.png" alt="Vulkan Natural Motion Blur" />
    
# Vulkan Natural Motion Blur

A fork of Natural Motion Blur 1.3.0 for Minecraft 26.1. It replaces Satin and the OpenGL post chain with a backend-neutral Blaze3D pass, which makes it work for both the Vulkan and OpenGL renderers.

This mod aims to mimic the way human vision motion blur works by blending frames together, reducing stroboscopic effects and making motion appear more fluent.

It is recommended to use the default strength value (1).

The config GUI can be accessed via these commands: ```/motionblur``` ```/mb```

## Requirements and Compatibility

- Minecraft 26.1 to 26.1.2 (built against 26.1.2)
- Fabric Loader 0.18.6 or newer (built with 0.20.1)
- Fabric API
- Cloth Config
- Java 25
- Optional: VulkanMod 0.6.6 or newer on Minecraft 26.1.x (tested with VulkanMod 0.6.8+26.1.2)

The blur is rendered through the Blaze3D frame graph instead of Satin or raw OpenGL calls, so it works with the default OpenGL renderer and with VulkanMod.

The shader adapts to the active GPU backend. On VulkanMod it uses zero-to-one clip depth and a top-left texture origin; on the OpenGL backend it uses the standard OpenGL clip depth range and texture coordinates. The depth input is sampled from the main render target's live depth texture, because VulkanMod does not expose a usable cached main depth view.

![thumbnail](https://raw.githubusercontent.com/bismicc/vulkan-natural-motion-blur/87f2ca89e90dfecae80372c356126e9d1030e4ec/docs/blur%20thumbnail.png)

## Feature List

- Velocity based motion blur that uses camera rotation, movement and depth information
- Blur Toggle, including an adjustable keybind (B by default)
- Refresh Rate Scaling, adjusts blur strength based on FPS relative to the display refresh rate
- Blur Strength Adjustment via the config screen or with `/motionblur <strength>` and `/mb <strength>`
- Blur Algorithm: BACKWARDS blurs behind movement only, CENTERED blurs in both directions (default)
- Depth Blur toggle: when disabled only camera rotation is blurred
- Third Person Rendering toggle (F5)
- Works with the vanilla OpenGL renderer and with VulkanMod

## Relationship to Natural Motion Blur

This fork is based on Natural Motion Blur 1.3.0, the 1.20.6 release. It is not based on the later 1.4.x releases or on upstream's 26.1 branch.

- Satin, an OpenGL only post-processing library, was removed and replaced with a Blaze3D frame-graph pass in `MotionBlurRenderer`.
- Upstream 1.4.x features are not included: OBS/Spout recording output, the YACL and ModMenu config screen, frame blending, hybrid and accumulation blur modes, and blur profiles.
- Upstream's own 26.1 branch declares itself incompatible with VulkanMod (`breaks: vulkanmod`); this fork exists to make the blur work on VulkanMod.

## Motionblur Example

The images and video below are from the original Natural Motion Blur mod.

![example1](https://raw.githubusercontent.com/bismicc/vulkan-natural-motion-blur/87f2ca89e90dfecae80372c356126e9d1030e4ec/docs/blur%20example.png)

[![Video Example](https://img.youtube.com/vi/Dxp989uGeBQ/maxresdefault.jpg)](https://www.youtube.com/watch?v=Dxp989uGeBQ "Motion Blur Example")
_Original mod made by Pasi with the help of IMS, What42Pizza and Romain H._
