package com.lite.shower.ui.theme

import android.content.Context
import android.util.TypedValue
import android.view.View

/**
 * 唯一非颜色设计常量源：尺寸(dp)、圆角(dp)、字号(sp)、行高(dp)与间距(dp)。
 * 对应 Pixso 变量集合 8:1286 中的非颜色变量及 Comp 系列母版标注值。
 * 组件只引用此处常量，不在页面或组件内部重复硬编码规格数值。
 */
object DesignTokens {
    // ---- 尺寸 height/* 与组件固有尺寸 ----
    const val HEIGHT_BUTTON: Int = 52
    const val HEIGHT_BUTTON_MD: Int = 44
    const val HEIGHT_BUTTON_SM: Int = 36
    const val WIDTH_BUTTON_SM: Int = 112
    const val HEIGHT_INPUT: Int = 44

    // ---- 圆角 radius/* ----
    const val RADIUS_BUTTON: Int = 14
    const val RADIUS_BUTTON_SM: Int = 10
    const val RADIUS_INPUT: Int = 12
    const val RADIUS_CARD: Int = 20
    const val RADIUS_MODAL: Int = 20
    const val RADIUS_CAPSULE: Int = 26

    // ---- 页面与分组间距 spacing/* ----
    const val WIDTH_PAGE_BASE: Int = 390
    const val SPACING_PAGE_X: Int = 16
    const val WIDTH_PAGE_CONTENT: Int = WIDTH_PAGE_BASE - 2 * SPACING_PAGE_X // 358
    const val PADDING_CARD: Int = 20
    const val PADDING_TILE: Int = 16
    const val SPACING_CARD_INNER: Int = 8
    const val HEIGHT_SECTION_HEADER: Int = 22
    const val PADDING_SECTION_HEADER_X: Int = 4
    const val SPACING_SECTION_HEADER_TO_CARD: Int = 12
    const val SPACING_GROUP: Int = 28
    const val SPACING_GROUP_WITH_HEADER: Int = 34

    // ---- 按钮内边距与字号 ----
    const val PADDING_BUTTON_X: Int = 20
    const val PADDING_BUTTON_SM_X: Int = 14
    const val TEXT_SIZE_BUTTON: Float = 15f
    const val LINE_HEIGHT_BUTTON: Float = 22f
    const val TEXT_SIZE_BUTTON_SM: Float = 13f
    const val LINE_HEIGHT_BUTTON_SM: Float = 20f

    // ---- 输入框 ----
    const val PADDING_INPUT_X: Int = 12
    const val TEXT_SIZE_INPUT: Float = 14f
    const val LINE_HEIGHT_INPUT: Float = 20f
    const val STROKE_INPUT_FOCUS: Float = 1.5f
    const val CURSOR_WIDTH: Int = 2

    // ---- 文字阶梯（字号 sp，除标注栏外不使用 10/11sp）----
    const val TEXT_SIZE_BRAND: Float = 18f
    const val TEXT_SIZE_HEADER_TITLE: Float = 18f
    const val LINE_HEIGHT_HEADER_TITLE: Float = 26f
    const val TEXT_SIZE_HERO: Float = 20f
    const val LINE_HEIGHT_HERO: Float = 28f
    const val TEXT_SIZE_DEVICE_NAME: Float = 24f
    const val TEXT_SIZE_BIG_STAGE: Float = 32f
    const val TEXT_SIZE_TIMER: Float = 76f
    const val TEXT_SIZE_CARD_TITLE: Float = 15f
    const val LINE_HEIGHT_CARD_TITLE: Float = 22f
    const val TEXT_SIZE_CARD_BODY: Float = 13f
    const val LINE_HEIGHT_CARD_BODY: Float = 20f
    const val TEXT_SIZE_SECTION_HEADER: Float = 14f
    const val LINE_HEIGHT_SECTION_HEADER: Float = 20f
    const val TEXT_SIZE_BODY: Float = 13f
    const val LINE_HEIGHT_BODY: Float = 21f
    const val TEXT_SIZE_CAPTION: Float = 12f
    const val LINE_HEIGHT_CAPTION: Float = 18f

    // ---- 顶部导航栏（HomeTopBar / SubPageHeader / RunningHeader / BackButton）----
    const val HEIGHT_HEADER: Int = 56
    const val X_BACK_BUTTON: Int = 12
    const val SIZE_BACK_BUTTON: Int = 40
    const val SIZE_HEADER_ICON: Int = 20
    const val STROKE_BACK_ICON: Float = 2.2f
    const val HEADER_SIDE_MARGIN: Int = 64
    const val SIZE_SETTINGS_BUTTON: Int = 38
    const val RADIUS_SETTINGS_BUTTON: Int = 19
    const val STROKE_SETTINGS_ICON: Float = 1.8f
    const val SPACING_HOME_LEFT_GROUP: Int = 10
    const val MIN_WIDTH_HEADER_STATUS_PILL: Int = 76
    const val HEIGHT_HEADER_STATUS_PILL: Int = 28
    const val RADIUS_HEADER_STATUS_PILL: Int = 14
    const val PADDING_HEADER_STATUS_PILL_X: Int = 10
    const val TEXT_SIZE_HEADER_STATUS_PILL: Float = 12f
    const val LINE_HEIGHT_HEADER_STATUS_PILL: Float = 18f

    // ---- 图标与说明竖条 ----
    const val SIZE_ROW_ICON_BOX: Int = 28
    const val STROKE_ICON: Float = 1.8f
    const val WIDTH_NOTE_ACCENT_BAR: Int = 3
    const val SPACING_NOTE_TEXT: Int = 10

    // ---- 品牌标识（BrandMark 外观由组件按需引用）----
    const val SIZE_BRAND_MARK: Int = 56
    const val RADIUS_BRAND_MARK: Int = 18
    const val BRAND_MARK_GLYPH_RATIO: Float = 0.72f
    const val SIZE_ICON_CLOSE: Int = 20

    // ---- 组件触控波纹半径参考 ----
    const val SIZE_ICON_TOUCH_TARGET: Int = 44

    // ---- Phase 1B：ControlBar（母版 4:33 / 9:2703 / 9:2088）----
    const val CONTROL_BAR_LEFT_WIDTH: Int = 96
    const val CONTROL_BAR_RIGHT_WIDTH: Int = 250
    const val CONTROL_BAR_RESULT_LEFT_WIDTH: Int = 120
    const val CONTROL_BAR_RESULT_RIGHT_WIDTH: Int = 226
    const val CONTROL_BAR_GAP: Int = 12
    const val CONTROL_BAR_HEIGHT: Int = 52
    const val CONTROL_BAR_TRACK_STROKE: Float = 1f
    const val CONTROL_BAR_END_WIDTH: Int = 144
    const val CONTROL_BAR_END_HEIGHT: Int = 44
    const val CONTROL_BAR_END_RADIUS: Int = 22
    const val CONTROL_BAR_END_INSET: Int = 4
    const val CONTROL_BAR_LEFT_SEGMENT_WIDTH: Int = 210
    const val CONTROL_BAR_TEXT_SIZE: Float = 14f
    const val CONTROL_BAR_STAGE_TEXT_SIZE: Float = 13f
    const val CONTROL_BAR_TIMER_TEXT_SIZE: Float = 17f
    const val CONTROL_BAR_TIMER_LINE_HEIGHT: Float = 24f
    const val CONTROL_BAR_DOT_SIZE: Int = 8
    const val CONTROL_BAR_DOT_MARGIN_START: Int = 16
    const val CONTROL_BAR_TEXT_GAP_DOT: Int = 8
    const val CONTROL_BAR_ANIM_DURATION_MS: Long = 360L
    const val CONTROL_BAR_INTERPOLATOR_X1: Float = 0.42f
    const val CONTROL_BAR_INTERPOLATOR_Y1: Float = 0f
    const val CONTROL_BAR_INTERPOLATOR_X2: Float = 0.58f
    const val CONTROL_BAR_INTERPOLATOR_Y2: Float = 1f

    // ---- Phase 1B：ModalShell / AppDialogs（母版 14:1078 / 14:1585 / 14:1590）----
    const val MODAL_WIDTH: Int = 358
    const val MODAL_PADDING: Int = 20
    const val MODAL_ITEM_SPACING: Int = 14
    const val MODAL_CONTENT_ITEM_GAP: Int = 12
    const val MODAL_PARAM_PADDING_V: Int = 12
    const val MODAL_PARAM_PADDING_H: Int = 14
    const val MODAL_PARAM_GAP: Int = 6
    const val MODAL_PARAM_TEXT_SIZE: Float = 13f
    const val MODAL_PARAM_LINE_HEIGHT: Float = 21f
    const val MODAL_RADIUS_PARAM: Int = 12
    const val MODAL_RADIUS_WARNING: Int = 12
    const val MODAL_WARNING_STROKE: Float = 1f
    const val MODAL_WARNING_ALPHA: Float = 0.25f
    const val MODAL_WARNING_TEXT_SIZE: Float = 12f
    const val MODAL_WARNING_LINE_HEIGHT: Float = 19f
    const val MODAL_BUTTON_GAP: Int = 10
    const val MODAL_CLOSE_SIZE: Int = 40
    const val MODAL_CLOSE_ICON_SIZE: Int = 20
    const val MODAL_TITLE_LINE_HEIGHT: Float = 28f
    const val OVERLAY_DESIGN_HEIGHT: Int = 778
    const val PHONE_DESIGN_HEIGHT: Int = 844
    const val DOCK_DESIGN_HEIGHT: Int = 80

    // ---- Phase 1B：StatusWidgets ----
    const val STATUS_PILL_MIN_HEIGHT: Int = 28
    const val STATUS_PILL_BADGE_MIN_HEIGHT: Int = 16
    const val STATUS_PILL_RADIUS: Int = 14
    const val STATUS_PILL_PAD_X: Int = 10
    const val STATUS_PILL_DOT_SIZE: Int = 6
    const val STATUS_PILL_DOT_GAP: Int = 6
    const val STATUS_PILL_TEXT_SIZE: Float = 12f
    const val STATUS_PILL_LINE_HEIGHT: Float = 18f
    const val STATUS_DOT_NEUTRAL_SIZE: Int = 8
    const val STEP_NODE_SIZE: Int = 22
    const val STEP_NODE_DOT_SIZE: Int = 8
    const val STEP_CONNECTOR_HEIGHT: Int = 2
    const val STEP_CONNECTOR_MIN_WIDTH: Int = 12
    const val STEP_LABEL_TEXT_SIZE: Float = 14f
    const val STEP_LABEL_LINE_HEIGHT: Float = 20f
    const val STEP_ITEM_GAP: Int = 8

    // ---- Phase 1B：ListRows（母版 8:1411 / 9:12412）----
    const val SETTINGS_ROW_HEIGHT: Int = 76
    const val SETTINGS_ROW_COMPACT_HEIGHT: Int = 64
    const val INFO_ROW_HEIGHT: Int = 88
    const val INFO_ROW_SINGLE_HEIGHT: Int = 80
    const val INFO_ROW_NOTE_HEIGHT: Int = 100
    const val ROW_PADDING_X: Int = 16
    const val ROW_TEXT_START_X: Int = 56
    const val ROW_TEXT_TOP: Int = 14
    const val ROW_SUBTITLE_TOP: Int = 39
    const val ROW_STATUS_WIDTH: Int = 126
    const val ROW_DIVIDER_HEIGHT: Int = 1
    const val ROW_TITLE_TEXT_SIZE: Float = 15f
    const val ROW_TITLE_LINE_HEIGHT: Float = 22f
    const val ROW_SUBTITLE_TEXT_SIZE: Float = 12f
    const val ROW_SUBTITLE_LINE_HEIGHT: Float = 18f

    // ---- Phase 1B：ThemeCards / ThemeLivePreview / BrandMark（母版 9:4423 / 14:2474 / 14:1993）----
    const val THEME_CARD_WIDTH: Int = 167
    const val THEME_CARD_HEIGHT: Int = 206
    const val THEME_CARD_THUMB_HEIGHT: Int = 164
    const val THEME_CARD_THUMB_RADIUS: Int = 22
    const val THEME_CARD_LABEL_TOP: Int = 178
    const val THEME_CARD_LABEL_HEIGHT: Int = 24
    const val THEME_CARD_LABEL_TEXT_SIZE: Float = 14f
    const val THEME_CARD_LABEL_LINE_HEIGHT: Float = 20f
    const val THEME_CARD_LABEL_ICON_SIZE: Int = 18
    const val THEME_CARD_SELECTED_STROKE: Float = 2.5f
    const val THEME_CARD_UNSELECTED_STROKE: Float = 1f
    const val THEME_CARD_CHECK_SIZE: Int = 26
    const val THEME_CARD_CHECK_MARGIN_TOP: Int = 11
    const val THEME_CARD_CHECK_ICON_SIZE: Int = 14
    const val THEME_CARD_X_LEFT: Int = 16
    const val THEME_CARD_X_RIGHT: Int = 207
    const val THEME_CARD_GAP: Int = 24
    const val THEME_LIVE_WIDTH: Int = 167
    const val THEME_LIVE_HEIGHT: Int = 196
    const val THEME_LIVE_RADIUS: Int = 16
    const val SIZE_BRAND_MARK_FIRST_LAUNCH: Int = 72
    const val RADIUS_BRAND_MARK_FIRST_LAUNCH: Int = 23

    // ---- Phase 1B：三处样板页（仅 debug 预览壳引用）----
    const val SAMPLE_HOME_DEVICE_NAME_TEXT_SIZE: Float = 22f
    const val SAMPLE_HOME_DEVICE_NAME_LINE_HEIGHT: Float = 32f
    const val SAMPLE_HOME_SUBTITLE_TEXT_SIZE: Float = 14f
    const val SAMPLE_HOME_SUBTITLE_LINE_HEIGHT: Float = 21f
    const val SAMPLE_HOME_CARD_GAP: Int = 14
    const val SAMPLE_HOME_FIRST_TITLE_TEXT_SIZE: Float = 24f
    const val SAMPLE_HOME_FIRST_TITLE_LINE_HEIGHT: Float = 34f
    const val SAMPLE_HOME_FIRST_DESC_TEXT_SIZE: Float = 14f
    const val SAMPLE_HOME_FIRST_DESC_LINE_HEIGHT: Float = 24f
    const val SAMPLE_RUNNING_TIMER_LINE_HEIGHT: Float = 92f
    const val SAMPLE_RUNNING_DEVICE_TEXT_SIZE: Float = 14f
    const val SAMPLE_RUNNING_DEVICE_LINE_HEIGHT: Float = 20f

    // ---- 积分专项：UiSwitch 公共基础开关（母版 37:1438）----
    const val SWITCH_TRACK_WIDTH: Int = 46
    const val SWITCH_TRACK_HEIGHT: Int = 28
    const val SWITCH_TRACK_RADIUS: Int = 14
    const val SWITCH_THUMB_SIZE: Int = 24
    const val SWITCH_THUMB_INSET: Int = 2
    const val SWITCH_STROKE: Float = 1f
    const val SWITCH_TOUCH_TARGET: Int = 48
    const val SWITCH_ANIM_DURATION_MS: Long = 150L

    // ---- 积分专项：StatusPill compact 变体（默认 28/r14 不变）----
    const val STATUS_PILL_COMPACT_HEIGHT: Int = 24
    const val STATUS_PILL_COMPACT_RADIUS: Int = 12

    // ---- 积分专项：BtnCapsule 96×32（母版 37:2257 实测 cornerRadius=16）----
    const val BTN_CAPSULE_WIDTH: Int = 96
    const val BTN_CAPSULE_HEIGHT: Int = 32
    const val BTN_CAPSULE_RADIUS: Int = 16
    const val BTN_CAPSULE_TEXT_SIZE: Float = 12f
    const val BTN_CAPSULE_LINE_HEIGHT: Float = 18f
    const val BTN_CAPSULE_PADDING_X: Int = 8

    // ---- 积分专项：CircleIcon 圆底图标容器（28/32）----
    const val CIRCLE_ICON_SIZE_SMALL: Int = 28
    const val CIRCLE_ICON_SIZE_LARGE: Int = 32
    const val CIRCLE_ICON_SYMBOL_TEXT_SIZE: Float = 16f
    const val CIRCLE_ICON_SYMBOL_LINE_HEIGHT: Float = 20f
    const val CIRCLE_ICON_GLYPH_RATIO: Float = 0.64f

    // ---- 积分专项：PointsCard（母版 37:2244，358×165 HUG）----
    const val POINTS_CARD_WIDTH: Int = 358
    const val POINTS_CARD_MIN_HEIGHT: Int = 165
    const val POINTS_CARD_PADDING_H: Int = 20
    const val POINTS_CARD_PADDING_V: Int = 16
    const val POINTS_CARD_SECTION_GAP: Int = 12
    const val POINTS_CARD_TOP_ROW_MIN_HEIGHT: Int = 24
    const val POINTS_CARD_BALANCE_ROW_MIN_HEIGHT: Int = 32
    const val POINTS_CARD_SIGN_ROW_MIN_HEIGHT: Int = 40
    const val POINTS_CARD_TITLE_GAP: Int = 2
    const val POINTS_CARD_TEXT_TO_CTA_GAP: Int = 10
    const val POINTS_CARD_AMOUNT_WIDTH: Int = 148
    const val POINTS_NUMBER_TEXT_SIZE: Float = 28f
    const val POINTS_NUMBER_LINE_HEIGHT: Float = 32f
    const val POINTS_AMOUNT_TEXT_SIZE: Float = 13f
    const val POINTS_AMOUNT_LINE_HEIGHT: Float = 20f
    const val POINTS_ROW_TITLE_TEXT_SIZE: Float = 14f
    const val POINTS_ROW_TITLE_LINE_HEIGHT: Float = 20f

    // ---- 积分专项：PointsDetailRow（母版 37:1442，318×64，分割线 x=44）----
    const val POINTS_DETAIL_WIDTH: Int = 318
    const val POINTS_DETAIL_ROW_HEIGHT: Int = 64
    const val POINTS_DETAIL_TEXT_X: Int = 44
    const val POINTS_DETAIL_TEXT_END_MARGIN: Int = 12
    const val POINTS_DETAIL_DIVIDER_INDENT: Int = 44
    const val POINTS_DETAIL_DIVIDER_HEIGHT: Int = 1
    const val POINTS_DETAIL_TOP_MARGIN: Int = 10
    const val POINTS_DETAIL_TIME_GAP: Int = 2
    const val POINTS_DETAIL_BADGE_PAD_X: Int = 8
    const val POINTS_DETAIL_BADGE_RADIUS: Int = 10
    const val POINTS_SEMIBOLD_TEXT_SIZE: Float = 14f
    const val POINTS_SEMIBOLD_LINE_HEIGHT: Float = 20f

    // ---- 积分专项：PointsDeductRow（母版 37:1434，318×84 HUG，r12）----
    const val POINTS_DEDUCT_WIDTH: Int = 318
    const val DEDUCT_ROW_MIN_HEIGHT: Int = 84
    const val POINTS_DEDUCT_PADDING_H: Int = 14
    const val POINTS_DEDUCT_PADDING_V: Int = 12
    const val POINTS_DEDUCT_LINE_GAP: Int = 2
    const val POINTS_DEDUCT_SWITCH_GAP: Int = 10

    // ---- Phase 5 P2：HomeTile（母版 Comp/HomeTile，172×172 HUG，padding/tile=16）----
    const val HOME_TILE_WIDTH: Int = 172
    const val HOME_TILE_GAP: Int = 14
    const val HOME_TILE_MIN_HEIGHT: Int = 172
    const val HOME_TILE_ICON_SIZE: Int = 28
    const val HOME_TILE_ICON_TEXT_GAP: Int = 10
    const val HOME_TILE_TITLE_TO_NUMBER_GAP: Int = 12
    const val HOME_TILE_NUMBER_TO_SUB_GAP: Int = 4
    const val HOME_TILE_SUB_TO_BOTTOM_GAP: Int = 14
    const val HOME_TILE_TEXT_SIZE_TITLE: Float = 12f
    const val HOME_TILE_LINE_HEIGHT_TITLE: Float = 18f
    const val HOME_TILE_NUMBER_TEXT_SIZE: Float = 28f
    const val HOME_TILE_NUMBER_LINE_HEIGHT: Float = 34f
    const val HOME_TILE_SUB_TEXT_SIZE: Float = 13f
    const val HOME_TILE_SUB_LINE_HEIGHT: Float = 20f
    const val HOME_TILE_LINK_TEXT_SIZE: Float = 12f
    const val HOME_TILE_LINK_LINE_HEIGHT: Float = 18f
    const val HOME_TILE_BOTTOM_MIN_HEIGHT: Int = 24

    // ---- Phase 5 P2：OrderListRow（母版 Comp/OrderListRow，318×64 HUG，左 32 圆底，文字 x=44，分割线 x=44）----
    const val ORDER_ROW_MIN_HEIGHT: Int = 64
    const val ORDER_ROW_PADDING_X: Int = 20
    const val ORDER_ROW_ICON_CIRCLE_SIZE: Int = 32
    const val ORDER_ROW_TEXT_START_IN_CONTENT: Int = 44
    const val ORDER_ROW_ICON_TEXT_GAP: Int = ORDER_ROW_TEXT_START_IN_CONTENT - ORDER_ROW_ICON_CIRCLE_SIZE
    const val ORDER_ROW_TEXT_END_MARGIN: Int = 12
    const val ORDER_ROW_RIGHT_MAX_WIDTH: Int = 96
    const val ORDER_ROW_TITLE_TEXT_SIZE: Float = 14f
    const val ORDER_ROW_TITLE_LINE_HEIGHT: Float = 20f
    const val ORDER_ROW_TIME_TEXT_SIZE: Float = 12f
    const val ORDER_ROW_TIME_LINE_HEIGHT: Float = 18f
    const val ORDER_ROW_TIME_GAP: Int = 2
    const val ORDER_ROW_DIVIDER_INDENT: Int = ORDER_ROW_PADDING_X + ORDER_ROW_TEXT_START_IN_CONTENT
    const val ORDER_AMOUNT_ROW_MIN_HEIGHT: Int = 28

    // ---- Phase 3 修复：扫码页（05 / 05A / 06）暗色取景与页内态 ----
    const val SCAN_VIEWFINDER_SIZE: Int = 240
    const val SCAN_VIEWFINDER_STROKE: Int = 2
    const val SCAN_CONTENT_BOTTOM_PADDING: Int = 170
    const val SCAN_BOTTOM_BAR_PADDING_V: Int = 14
    const val SCAN_BOTTOM_BAR_EXTRA_BOTTOM: Int = 16
    const val SCAN_DARK_STROKE: Int = 1
    const val SCAN_CARD_MARGIN_H: Int = 24
    const val SPACING_SCAN_8: Int = 8
    const val SPACING_SCAN_10: Int = 10
    const val SPACING_SCAN_14: Int = 14
    const val SPACING_SCAN_16: Int = 16
    const val SPACING_SCAN_20: Int = 20

    // ---- 导航动效（R5-A）----
    const val NAV_SLIDE_DURATION_MS: Long = 260L
    const val NAV_FADE_DURATION_MS: Long = 200L
    const val NAV_EASE_X1: Float = 0.215f
    const val NAV_EASE_Y1: Float = 0.61f
    const val NAV_EASE_X2: Float = 0.355f
    const val NAV_EASE_Y2: Float = 1f

    // ---- 导航手势（R5-B v3）----
    const val NAV_SWIPE_MIN_DISTANCE_DP: Int = 64
    const val NAV_SWIPE_DOMINANCE: Float = 1.5f
    const val NAV_SWIPE_MIN_VELOCITY_DP_S: Float = 400f
    const val NAV_SWIPE_EDGE_GUARD_DP: Int = 8

    // ---- 跟手拖拽（R5-C）----
    const val NAV_DRAG_CAPTURE_DP: Int = 24
    const val NAV_DRAG_COMMIT_FRACTION: Float = 0.35f
    const val NAV_DRAG_FLING_MIN_FRACTION: Float = 0.12f
    const val NAV_DRAG_PARALLAX: Float = 0.25f
    const val NAV_DRAG_SETTLE_MIN_MS: Long = 80L

    // ---- T7 优惠券（P3）— 仅尺寸/字号，无颜色 Token ----
    const val COUPON_ROW_TITLE_TEXT_SIZE: Float = 14f
    const val COUPON_ROW_TITLE_LINE_HEIGHT: Float = 20f
    const val COUPON_ROW_LINE_GAP: Int = 2
    const val COUPON_ROW_LINK_GAP: Int = 10
    const val COUPON_ITEM_PADDING: Int = 16
    const val COUPON_ITEM_FACE_TEXT_SIZE: Float = 22f
    const val COUPON_ITEM_FACE_LINE_HEIGHT: Float = 28f
    const val COUPON_ITEM_FACE_NOTE_GAP: Int = 4
    const val COUPON_ITEM_FACE_TO_INFO_GAP: Int = 12
    const val COUPON_ITEM_TITLE_TEXT_SIZE: Float = 14f
    const val COUPON_ITEM_TITLE_LINE_HEIGHT: Float = 20f
    const val COUPON_ITEM_LINE_GAP: Int = 2
    const val COUPON_ITEM_LIST_GAP: Int = 12
    const val COUPON_RADIO_SIZE: Int = 20
    const val COUPON_RADIO_STROKE_WIDTH: Float = 1.5f
    const val COUPON_RADIO_GAP: Int = 10
    const val COUPON_RADIO_CHECK_SIZE: Int = 14
    const val COUPON_SELECTOR_OPTION_MIN_HEIGHT: Int = 56
    const val COUPON_SELECTOR_OPTION_PADDING: Int = 16
    const val COUPON_SELECTOR_OPTION_GAP: Int = 12
    const val COUPON_SELECTOR_LIST_MAX_HEIGHT: Int = 340

}

fun Context.dp(value: Int): Int =
    (value * resources.displayMetrics.density + 0.5f).toInt()

fun Context.dp(value: Float): Int =
    (value * resources.displayMetrics.density + 0.5f).toInt()

fun View.dp(value: Int): Int =
    (value * resources.displayMetrics.density + 0.5f).toInt()

fun View.dp(value: Float): Int =
    (value * resources.displayMetrics.density + 0.5f).toInt()

fun spToPx(context: Context, valueSp: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, valueSp, context.resources.displayMetrics)


