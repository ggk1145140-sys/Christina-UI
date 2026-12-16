# Christina UI · 技术决策

以用户 V1.0 任务书和 2026-12-17 补充决策为准。Gemini 原始技术报告原样保留于 `research/Christina_UI_Gemini_Research_Original.docx`；示例代码不作为实现依据。本文区分已编译的代码、设计决定和待验证项。

## 1. 窗口、权限与前台服务

- 常规灵动岛/桌宠使用 `TYPE_APPLICATION_OVERLAY`，默认关闭，用户打开模块时再请求悬浮权限。捕获前台服务启动失败并反馈；锁屏/权限等受保护界面不得尝试覆盖。不会要求无障碍或主动绕过系统。未来的可选增强在用户明确开启后才可工作，不读取第三方页面文字、不模拟未获授权的操作。
- 以 WindowMetrics/WindowInsets、DisplayCutout 作为初始几何信息，留手调坐标和共存偏移。系统层级不是公开的原子岛开关：不尝试自动关闭原子岛，vivo 真机共存尚未确认。
- 小窗尺寸随内容变化，不建整屏透明挡层。启用 `FLAG_NOT_FOCUSABLE` 等必要标志，拖动只在桌宠本身的小窗内接收。Android 12+ 不可信触摸限制不能简单理解成「所有情况下 alpha ≤ 0.8」；测试单层、多层相交和敏感窗口的系统行为，用户手势不被无故吃掉。
- 用显式用户入口启动 `specialUse` FGS、显示运行通知和停止按钮。通知权限、悬浮权限和媒体监听独立；权限被撤销时停止对应监听、动画和窗口。不要把通知监听或省电白名单当永久保活。AppWidget 与 WallpaperService 由系统宿主管理，关闭悬浮后无需 FGS。

## 2. 玻璃与动画

- API 33+ 的 AGSL 只能采样应用本身提供的内容；应用内背景可用着色器折射，API 31/32 退到 RenderEffect 与光学近似。AppWidget 用预渲染/渐变玻璃色块，不假装实时读取桌面。
- 只有跨窗模糊公开能力启用且视觉效果实际可接受时才使用；在合适窗口将 capability listener 和布局参数与生命周期绑定。系统禁用时增强纸面染色/对比，让文本仍可读，不使用常驻 MediaProjection 截屏。该能力能否在 TYPE_APPLICATION_OVERLAY 与 OriginOS 上正确呈现，是验收项，不是承诺。
- 灵动岛的开合力学保留当前位移和速度，手势/新活动可以改目标。用 Choreographer 对齐，静止时停止回调；减少动态或动画速度为零时直接到位。不要把时间表动画的视觉结果标成物理弹簧。

## 3. 桌宠与实时 3D

- **默认 2D**：依据原 Q 版三视图制作合格透明图和一致锚点的动画序列，未审核的 3D 草稿与由其生成的 PNG 不进入公开成品。静止停帧，互动播放，隐藏停止调度。只有 2D 单图时把弹跳/呼吸写作程序动效，不称为逐帧绘制的嘴型。
- **正式 3D 路线 Filament / gltfio**：固定可取得且实编通过的 Maven 版本与依赖，记录供应链、ABI、授权及体积。从独立 engine + 明确渲染线程开始，在场景、透明 TextureView 合成及真机稳定后，才比较共享 Engine／多 SwapChain；不预设共享一定更省。
- Filament 技术验收：确认透明 clear、TRANSLUCENT view、透明 SwapChain、预乘 Alpha、IBL 或明确方向光、相机 framing 和设备回退。GLB 骨骼 actions 与每个 Renderable 实际 Morph 名称建立映射，不把索引 0 当通用眨眼。每帧动画和表情应用的先后明确；资源先停止调度，再拆 Surface/SwapChain、移除场景实体、销毁 ResourceLoader/AssetLoader/材质、View/scene/camera、renderer、Engine，按当前 API 验证实际可销毁对象。
- 内部 GLES 验证器仅作评估和无依赖实验，未通过设备验收不能当 Filament 或默认启用；正式虚拟角色资源需先过用户审美检查。标准与低模各自用 glTF 动作、权重、UV、贴图和 Alpha 验证，性能以目标设备可重复测量为准。

## 4. 系统集成

- MediaSessionManager + 已启用 NotificationListenerService 读取真实可公开的控制器、元数据及 PlaybackState actions。切换会话解除旧 callback；授权撤回清除媒体、封面和临时消息，不能继续显示旧数据。通知白名单优先，默认隐藏内容，验证码和支付场景过滤。无真实音频频谱时只画明确标识的装饰波形，歌词仅支持本地或正式公开接口。
- Live Updates 只考虑应用自己管理的、持续且有明确开始结束的活动（如用户启动的倒计时）。API 36 结合普通通知权限、`POST_PROMOTED_NOTIFICATIONS`、promotion request、匹配的通知样式和公开资格检查，并记录实际是否被系统推广。没有权限时降级为正常通知。不能借此提升其它应用镜像通知或假装一定进入 OriginOS 原子岛。
- RemoteViews + AppWidget 是真实宿主路线；编辑器是预览，不代表宿主布局、动画或刷新。壁纸走系统预览/应用路径，视频/GIF 依据系统解码器。
- 主题 ZIP、位图和自定义 SVG 先验证再导入。禁止路径穿越、任意代码、任意外部 URL 与无界解压/解码；保存只写本地。

## 公开参考

- Android [窗口 LayoutParams](https://developer.android.com/reference/android/view/WindowManager.LayoutParams) · [窗口层间模糊](https://source.android.com/docs/core/display/window-blurs)
- Android [前台服务后台启动限制](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start) · [Live Updates](https://developer.android.com/develop/ui/views/notifications/live-update)
- Android [MediaSessionManager](https://developer.android.com/reference/android/media/session/MediaSessionManager) · [AppWidget](https://developer.android.com/develop/ui/views/appwidgets)
- [Filament 上游](https://github.com/google/filament) · [Filament 官方文档](https://google.github.io/filament/)
