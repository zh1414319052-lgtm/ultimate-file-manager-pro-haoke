# UFM Pro — 冰川磨砂浅色（Style A）动态交互规格

基于选定视觉方案 `A（Glacier Editorial Light）`（基准 `ufm_style_a.haoke-ui.json`，参考图 `style_a_glacier_light_1797588239459.jpg` SHA-256 `a6af9dac97e455b8927b5aab22aa514ae3d86b558de249497d2a081d5d4adc3e`）制定，遵循 Android 原生 View 合成层动画与 120Hz 流畅度红线（仅驱动位移、缩放、透明度与原生 Ripple；禁止在滚动列表项挂载实时模糊）。

## 开源设计规则映射

- **U1 共享语义参数（UI UX Pro Max）** → 统一 `values/colors.xml`、`values-night/colors.xml` 与 M3 全部 5 级 `colorSurfaceContainer*` 令牌，消除弹窗/菜单默认淡紫色与多页风格漂移。
- **I2 字体承担角色（Impeccable typeset）** → 区分品牌标题（`20sp` Black）、分区标题（`18sp` Bold）、卡片标题（`15–16sp` Bold）、次级说明（`12–13sp` Regular）与数值百分比（等宽对齐数字）。
- **I3 原生安全区分开核查（Impeccable native audit）** → 按真机 `1080×2376` / `480 dpi`（`360×792 dp`）实际 `WindowInsets` 适配顶部状态栏与底部手势区，不把概念图模拟打孔黑点带入代码。
- **A2 控件与品牌分工（Android Compose Samples / Jetsnack）** → 保留原生 M3 导航、触控水波纹与色盲无障碍覆写链，用钴蓝主色（`#1D4ED8`）与冷灰细描边（`#E3E8EF`）承担品牌识别。

## 关键动效清单

| 动效 ID | 页面 / 对象 ID | 目的 | 触发与前置状态 | 起始 → 目标状态 | 变化属性 | 时长与曲线 | 中断 / 反向 | 业务提交 | 减少动态效果替代 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `MOT-01` | 全局页面 `UFM.WindowAnimation` | 表达层级推入与返回 | 启动 / 关闭子 Activity | 进入：`tx +100%→0`；返回：`tx 0→+100%` | `translationX`、`alpha` | 复用工程 `@anim/ufm_slide_in_*`（`~250ms`） | 交由系统窗口动画引擎即时反向 | 不依赖动画回调 | 系统关闭动画时直接切换 |
| `MOT-02` | 首页 `appBarHome` + 固定顶栏 `layoutHeader` | 释放滚动空间同时保持标题稳定 | 上滑 / 下滑 `recyclerStorage` | 搜索/存储卡/分类行随滚收起，顶栏保持固定且底色高不透（`#F5EEF2F7`） | `translationY`（`CoordinatorLayout` 驱动） | 手指跟手 `1:1` + 系统 fling 减速 | 反向滑动立即跟手拉回 | 纯视图联动 | 保持 `1:1` 滚动无额外弹跳 |
| `MOT-03` | 首页分类方块 / 快捷胶囊 / 搜索胶囊 | 提供即时触控确认 | `ACTION_DOWN` / 点击 | `ripple` 钴蓝 10% 水波纹 + 原生按下态 | `Drawable` Ripple + 背景色 | 系统 M3 Ripple（`~150ms`） | `ACTION_CANCEL` 立即淡出 | 点击立即触发 `startActivity` | 保留淡入淡出高亮无缩放 |
| `MOT-04` | 首页视图切换 `btnToggleGrid` / `btnToggleList` | 明确网格与分类列表模式切换 | 点击切换按钮 | 激活态背景胶囊切换至 `@color/ufm_primary_blue_light`，图标着色 `@color/ufm_primary` | `background`、`imageTintList`、列表平滑过渡 | `180ms` `FastOutSlowIn` | 连点直接以最新状态为准 | 立即持久化 `MainMenuViewModeManager` | 直接瞬切 |
| `MOT-05` | 弹窗与下拉菜单 `UFM.Dialog` / `UFM.PopupMenu` | 建立前景焦点、避免透字 | 打开 / 关闭对话框或溢出菜单 | 遮罩 `alpha 0→0.45`，卡片 `scale 0.96→1.0` + `alpha 0→1` | `alpha`、`scaleX/Y`（M3 默认） | 复用 M3 `~200ms` 标准强调减速 | 返回键 / 点外部即时关闭 | 关闭不误提交确认操作 | 直接显隐 |
| `MOT-06` | 重复文件批量删除撤销 & 双面板同步 | 明确异步进度与可撤销状态 | 点击删除 / 同步 | 按钮防双击禁用 → `ProgressBar` → 完成摘要弹窗显示撤销按钮 | `isEnabled`、`visibility` | 无人工延迟，随真实 IO 结束 | 关闭弹窗不中断后台恢复 | 由协程与 `RecycleBinManager` 状态驱动 | 相同 |

## 证据状态

- **规格已定义**：`MOT-01` ~ `MOT-06`
- **应用已实现 / 真机已验证**：待 `2.3.3-haoke.3` 正式版构建并安装到真机 `ee723f1e` 采样 `dumpsys gfxinfo` 后更新至 `交付说明.md`。
