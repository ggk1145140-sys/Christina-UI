# Christina Chibi | GuouG Studio

这是依据 GGK 提供的 Christina Q 版三视图重新建立的真正三维角色，可编辑、可变形。采用白紫中式幻想裙、发结与流苏、层叠银发、淡紫眼、分节龙角、尖耳、双翼和银白尾巴。是移动端风格化改编，不是参考画的逐笔复刻。刺绣、尾鳞和鞋部装饰有简化，材质用低成本色阶来表现，不提供写实 PBR 法线/粗糙度图或完整手绘纹样。

## 文件
- `Christina_Chibi.blend`：Blender 4.3.2 源文件。未启用动作的 A-Pose；网格按服装、身体、头面、发束、翼、尾及配饰分开，动作保存在 Action 与默认静音的 NLA 轨道。播一个动作请在 Action Editor 选择目标 Action，或仅取消静音对应 NLA 轨。
- `Christina_Chibi.glb`、`Christina_Chibi_Low.glb`：glTF 2.0 实时版，包含骨骼、动画、变形目标、内嵌纹理。不需要外部贴图文件、不使用 Draco 或 meshopt。
- `Textures`：分别为 2048² 与 1024² 的自制 sRGB 色阶图集；GLB 已内嵌。
- `Renders`：Blender 实际渲染的透明底正、侧、背和四分之三视图，不是概念图。
- `Sprites`：从源模型和同名动作实际渲染的透明 RGBA 帧。序列采样是移动端备用，不等于 30 FPS 完整动画；名称映射、实际帧数和建议帧率见两个 JSON。
- `Animations.json`：动作时长及循环标记。GLB 里的 loop 由调用方控制，并不自动循环。
- `toon_reference.glsl`：可选的卡通明暗函数，供自己的渲染器接入；不是 GLB 的依赖。
- `build.py`、`render.py`：重建与重渲脚本，非唯一交付物。通过 Blender 命令行执行。

## 实时接入
建议先测试低模。GLB 为一份蒙皮、47 个骨骼和 7 个网格组，每组一个同图集材质。新增表现先试动画混合，不要默认增加骨骼或网格。透明背景由渲染器的透明清屏/表面合成设置决定，模型并非通体透明。不可见、锁屏或暂停时，应用层应停止 Choreographer 更新及动画渲染；Android 桌宠触控、状态机、帧率策略均属于应用层。

- 面部：眼球骨 `eye.L/R` 独立控制视线，`blink.L/R` 执行 Blink 动作。面部形变由左右眼、口部分组；数量与名称请看 GLB 的 targetNames。两眼各有 Closed 和对应侧 Blink，口部支持 Smile、A/I/U/E/O。Happy、Shy、Angry、Sad、Surprise、Sleepy 在多个分组中有同名形变，可同时设置。不要叠加骨骼眨眼和满权重闭眼形变，否则会过度压缩。
- 运动：Walk / Run 是原地循环。实际屏幕位移由 Android 控制。Jump 有真实根骨竖直位移。Sit 从站姿进入坐姿后保持，Sleep 是趴姿的短循环，WakeUp 从睡姿返回。其它动作在 `Animations.json` 单列。
- 控制：独立骨包括头颈、眼睛、前侧后发、左右翼及翼尖、七段龙尾、裙摆、袖口、发饰与束腰流苏。裙摆、发束是手工权重/关键帧，不使用布料物理。大幅度自定义姿势可能穿模，未对全部组合姿势做逐帧穿插检查。
- 发色和衣裙优先使用低强度漫反射与淡紫色阴影；GLB 用标准 glTF 材质，可用 Filament 或其它兼容渲染器加载。附加 toon 方案需要接入本地着色器；本模型包没有在目标 vivo 真机测试耗电、帧率或触控。
- Sprite 后备：保留源帧名 `00.png` 等顺序。用 `idle` 兜底，互动结束再切回待机，而不是以帧的左上角作为角色拖动锚点。各种姿势共享同一画布。

## 授权与可复现
网格、UV、调色图集、动作和渲染由本项目根据 GGK 提供的形象参考新建，未导入其它游戏模型、付费 SDK 或外部贴图。参考图由用户提供，未并入交付包；分发角色前请确认原角色及参考图的权利归属。未附第三方素材许可。

```sh
blender -b -P build.py --
blender -b -P build.py -- --low
blender -b Christina_Chibi.blend -P render.py -- --portraits
blender -b Christina_Chibi.blend -P render.py --
blender -b Christina_Chibi.blend -P render.py -- --extra
```
