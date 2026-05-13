# LockSizer 锁屏时钟效果可行性评估

## 结论

可以通过 `LSPosed + libxposed API 101` 做这个项目，但要把目标分清：

- `可直接实现`：自定义数字字体、字重、字号、位置、基础动态颜色、渐变、壁纸区域取色联动。
- `可实现高相似方案`：基于锁屏壁纸位图做“文字内部映射壁纸颜色/纹理”的近似 iOS 效果，并叠加局部对比度补偿。
- `当前静态证据不足以承诺完全等同 iOS`：真正意义上“直接读取最终合成后底层图层像素，再做系统级 vibrancy/compositor 混合”的效果，Android 这套现有锁屏时钟代码里没有现成入口，LSPosed 也不是天然就能拿到最终合成缓冲区。

更务实的判断是：

- 这个项目适合做。
- 一期目标应该定为“做出非常接近 iOS 的锁屏时间视觉效果”，不要把一期目标写成“100% 复刻 iOS 底层振彩管线”。

## 本次确认到的静态事实

### 1. 锁屏时间控件层级和你提供的信息一致

依据来自实际文件内容：

- `systemui_apktool/res/layout/mz_keyguard_screen_weather_and_date_widget.xml`
- `systemui_apktool/res/layout/mz_keyguard_screen_date_clock.xml`
- `systemui_apktool/res/layout/mz_keyguard_screen_weather_and_date_widget_core.xml`

可以确认：

- 根容器 id 是 `com.android.systemui:id/time`
- 中间时钟容器 id 是 `com.android.systemui:id/normal_clock_view`
- 数字时间布局 id 是 `com.android.systemui:id/clock1`

这说明你给的控件路径不是猜测，和当前仓库里的静态资源一致。

### 2. 这套锁屏时钟不是普通 TextClock，而是 Flyme 自定义 View

依据来自实际文件内容：

- `systemui_jadx/sources/com/flyme/keyguard/clock/KeyguardWeatherDateView.java`
- `systemui_jadx/sources/com/flyme/keyguard/clock/KeyguardDateClockView.java`
- `systemui_jadx/sources/com/flyme/keyguard/clock/DigitalClockForLockScreenExt.java`
- `systemui_jadx/sources/com/flyme/keyguard/clock/FlymeDigitalClockForLockScreenExt.java`
- `systemui_jadx/sources/com/flyme/keyguard/clock/DigitalClockAndWeatherForLockScreen.java`
- `systemui_jadx/sources/com/flyme/keyguard/clock/FlymeDigitalClockLockScreen.java`

可以确认：

- `time` 对应的是 `KeyguardWeatherDateView` 或 `KeyguardDateClockView`
- `normal_clock_view` 对应的是 `DigitalClockForLockScreenExt` 或 `FlymeDigitalClockForLockScreenExt`
- 真正的数字视图由 `DigitalClockAndWeatherForLockScreen` / `FlymeDigitalClockLockScreen` 动态生成

### 3. 时间数字本身当前就是动态拼出来的

依据来自实际文件内容：

- `DigitalClockAndWeatherForLockScreen.java`
- `FlymeDigitalClockLockScreen.java`

可以确认：

- `setClockImageList(...)` 会逐个字符生成时间视图
- `getTimeView(...)` 会为每个字符返回一个 `View`
- 非主题图片时间场景下，返回的是 `TextView` / `NoPaddingTextView`
- 某些场景下也可能返回 `ImageView`

这点非常关键，因为它直接决定了可行的 Hook 粒度：

- 可以在“单个数字 View 创建时”介入
- 也可以在“整个时钟重新排版后”介入

### 4. 当前锁屏时间已经具备动态颜色和渐变机制

依据来自实际文件内容：

- `DigitalClockForLockScreenExt.java`
- `FlymeDigitalClockForLockScreenExt.java`
- `AutoColorUtil.java`
- `GradientLinearLayout.java`

可以确认：

- 锁屏时钟会在壁纸颜色变化时调用 `updateColors(...)`
- `AutoColorUtil` 会从 `LockWallpaperRepository` 读取 `areaColor` / `statusBarColor`
- `GradientLinearLayout` 已经在用 `saveLayer + LinearGradient + PorterDuff.Mode.SRC_IN` 做遮罩式渐变绘制

这说明系统现有实现已经不是“纯白静态字”，而是已有“颜色跟随壁纸”和“遮罩式渐变”的基础。

### 5. SystemUI 里确实存在锁屏壁纸位图与区域映射能力

依据来自实际文件内容：

- `systemui_jadx/sources/com/flyme/systemui/wallpaper/data/repository/LockWallpaperRepository.java`
- `systemui_jadx/sources/com/flyme/systemui/wallpaper/data/repository/LockWallpaperCollection.java`
- `systemui_jadx/sources/com/flyme/systemui/wallpaper/WallpaperBlurDrawable.java`
- `systemui_jadx/sources/com/flyme/systemui/wallpaper/WallpaperBlurDrawableManager.java`

可以确认：

- `LockWallpaperRepository` 暴露了壁纸颜色流
- `LockWallpaperCollection` 里有 `coveredLockWallpaper` 和 `blurLockWallpaper`
- `WallpaperBlurDrawable` 使用 `BitmapShader`，并根据 View 的全局矩阵把壁纸位图映射到某个控件区域

这不是“只能拿到一个主题色”，而是已经有“拿到壁纸位图并按控件区域映射”的证据。

### 6. 锁屏时间自身会把边界写出去

依据来自实际文件内容：

- `DigitalClockForLockScreenExt.java`
- `FlymeDigitalClockForLockScreenExt.java`

可以确认：

- 代码会把 `clockLayout` 的屏幕坐标和尺寸写入 `Settings.System`
- 写入键名是 `bomb_wallpaper_bound_lock_position`

这说明 Flyme 自己就把“时间区域边界”当成壁纸相关特效输入，而不是完全没有位置语义。

### 7. 现有模块已经是 API 101 结构，可以作为新项目参考

依据分两类：

- `search_context` 命中 `FlymeStatusBarSizer/HOOK_CHAINS.md` 与 `FlymeStatusBarSizer.java`
- 实际文件内容命中 `FlymeStatusBarSizer/app/build.gradle`

可以确认：

- 现有模块通过 `XposedModule.onPackageLoaded(...)` 在 `com.android.systemui` 进程中装 hook
- `FlymeStatusBarSizer/app/build.gradle` 使用的是 `io.github.libxposed:service:101.0.0`
- `FlymeStatusBarSizer/app/build.gradle` 使用的是 `io.github.libxposed:api:101.0.1`

所以 `LockSizer` 走同一套 API 101 路线是成立的。

## 和你目标效果的逐项对应

### 1. Vibrancy / 鲜艳度效果

从当前静态证据看，`完全意义上的 iOS vibrancy` 不能直接下结论说现成就有，但 `做高相似实现` 是可行的。

原因：

- 当前锁屏时钟已经有壁纸区域颜色联动
- SystemUI 已经能拿到锁屏壁纸位图
- `WallpaperBlurDrawable` 已经证明“按 View 位置把壁纸贴到目标区域”这条技术路径在这个 ROM 里是存在的

因此可以做的方案是：

- 在时钟数字层内部，用壁纸位图采样结果作为文字内部填充
- 再叠加饱和度、亮度、对比度修正

这会得到非常接近“背景色渗入文字”的效果。

但要说明白：

- 这更像“基于锁屏壁纸位图的文字遮罩采样”
- 不等于已经证明可以直接读取“最终锁屏所有图层合成后的底层像素”

### 2. Blend Mode / 图层混合

从当前静态证据看，做“混合感”是可行的，但不建议先把实现路径押在 `RuntimeShader / RenderEffect` 上。

原因：

- 当前锁屏代码里已经有 `PorterDuff`、`SRC_IN`、`saveLayer` 一类绘制手法
- 系统壁纸相关代码里已有 `BitmapShader`
- 当前仓库静态内容不足以证明目标机型锁屏这套代码一定已经跑在适合直接挂 `RuntimeShader` 的路径上

更稳的路线是：

- 先用 `BitmapShader`、`Canvas`、`saveLayer`、遮罩文本路径做第一版
- 如果后续运行时确认目标系统支持并且效果收益明显，再评估 AGSL / `RuntimeShader`

### 3. 动态对比度补偿

从当前静态证据看，这部分是可实现的，而且比前两项更稳。

原因：

- 当前系统已有 `areaColor`、`statusBarColor`、`brightLevel`
- 也已有锁屏壁纸位图

所以可以做：

- 取时间区域对应的局部亮度均值
- 针对每个数字或整块时间区域动态提高/压低亮度
- 边缘额外增加描边、阴影、双层遮罩或局部 alpha 修正

这部分不依赖 compositor 级能力，主要是自定义绘制策略问题。

## 对 LSPosed 方案的实际判断

### 可以做的部分

- Hook `com.android.systemui` 进程
- 拿到 `time` / `normal_clock_view` / `clock1` 这条时钟链路
- 在数字创建时替换字体、字重、字号
- 在数字刷新后重做自定义绘制
- 接入壁纸颜色、壁纸位图、局部亮度判断
- 在壁纸变化、息屏亮屏、锁屏配置变化后重新应用效果

### 不应轻易承诺的部分

- 直接复刻 iOS 私有 vibrancy 管线
- 保证和 iOS 一模一样的像素级结果
- 在未验证运行时性能前就承诺 120Hz 零掉帧

## 为什么我认为这个项目值得做

因为当前 ROM 并不是从零开始：

- 它已有自定义锁屏时钟 View
- 已有壁纸区域取色
- 已有梯度遮罩
- 已有壁纸位图映射到控件区域的实现
- 已有锁屏时间边界输出

这几个条件同时出现，说明它比“普通 AOSP 锁屏时钟”更适合做这种视觉特效。

## 推荐实现路线

### 第一阶段：先做“可稳定落地”的高相似版

建议目标：

- 强制时钟走文本数字路径，而不是主题图片数字路径
- 替换成 iOS 风格数字字体
- 对时间数字做壁纸位图填充或局部颜色采样填充
- 做基础对比度补偿
- 覆盖锁屏壁纸变化、亮灭屏、时间 tick、配置更新后的重绘

这一阶段做完，就已经会有明显的 iOS 锁屏时间观感。

### 第二阶段：再评估更重的 shader 路线

前提是运行时再确认：

- 目标 ROM / Android 版本
- 锁屏窗口里能否稳定使用 `RuntimeShader`
- 性能和兼容性是否可接受

当前仓库静态内容不足以证明这一阶段必然值得做。

## 建议优先 Hook 的类

这部分结论来自实际文件内容，不是猜测：

- `com.flyme.keyguard.clock.KeyguardWeatherDateView`
- `com.flyme.keyguard.clock.KeyguardDateClockView`
- `com.flyme.keyguard.clock.DigitalClockForLockScreenExt`
- `com.flyme.keyguard.clock.FlymeDigitalClockForLockScreenExt`
- `com.flyme.keyguard.clock.DigitalClockAndWeatherForLockScreen`
- `com.flyme.keyguard.clock.FlymeDigitalClockLockScreen`

优先关注的方法方向：

- `onFinishInflate`
- `getTimeView`
- `setClockImageList`
- `addImageViewToClock`
- `updateColors`
- `updateTime`
- `onLockScreenDataChanged`

## 当前已知风险

### 1. 时间数字不一定总是文本

依据来自 `DigitalClockAndWeatherForLockScreen.java` 与 `FlymeDigitalClockLockScreen.java`：

- 某些场景下系统可能走主题图片时间

这意味着：

- 如果不处理这条分支，单纯替换 `Typeface` 可能不会生效

### 2. 有两套锁屏时钟实现

依据来自实际文件内容：

- `KeyguardWeatherDateView + DigitalClockForLockScreenExt`
- `KeyguardDateClockView + FlymeDigitalClockForLockScreenExt`

这意味着：

- 新模块不能只 hook 一套，否则会出现不同锁屏样式下效果不一致

### 3. AGSL 路线当前证据不足

虽然 Android 图形栈理论上支持，但当前仓库静态内容不足以证明：

- 目标机型系统版本
- 锁屏实际渲染路径
- 在这套 Flyme Keyguard 里直接挂 AGSL 的收益是否高于成本

所以这条路目前只能算候选，不应作为一期前提。

## 最终判断

`LockSizer` 作为 `LSPosed API 101` 新项目是可行的。

更准确的项目定义应当是：

- `可以通过 LSPosed 在当前 Flyme SystemUI 锁屏时钟上实现 iOS 风格的高相似时间效果`
- `其中字体、局部壁纸映射、动态取色、对比度补偿可行性高`
- `而完全等同 iOS 底层 vibrancy/compositor 效果，当前静态证据不足以直接承诺`

如果后续正式开工，我建议先按“文本数字 + 壁纸位图遮罩 + 对比度补偿”的方向做第一版，而不是一开始就押注 AGSL。
