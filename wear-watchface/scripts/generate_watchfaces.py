#!/usr/bin/env python3
"""
Deterministic generator for Wear OS Watch Face Format XMLs:
  - wear-watchface/src/wff1/res/raw/watchface.xml (WFF v1, Wear OS 4/5/6 compatible)
  - wear-watchface/src/wff4/res/raw/watchface.xml (WFF v4, Wear OS 6+ native photos & GOAL_PROGRESS)

Run from repository root:
    python3 wear-watchface/scripts/generate_watchfaces.py
"""

from __future__ import annotations

import math
import os
import re
import xml.etree.ElementTree as ET
from dataclasses import dataclass

CANVAS = 450
CX = 225
CY = 225

RANGED_RATIO = (
    "clamp(([COMPLICATION.RANGED_VALUE_MAX] &gt; [COMPLICATION.RANGED_VALUE_MIN]) ? "
    "(([COMPLICATION.RANGED_VALUE_VALUE] - [COMPLICATION.RANGED_VALUE_MIN]) / "
    "([COMPLICATION.RANGED_VALUE_MAX] - [COMPLICATION.RANGED_VALUE_MIN])) : 0, 0, 1)"
)

GOAL_RATIO = (
    "clamp(([COMPLICATION.GOAL_PROGRESS_TARGET_VALUE] &gt; 0) ? "
    "([COMPLICATION.GOAL_PROGRESS_VALUE] / [COMPLICATION.GOAL_PROGRESS_TARGET_VALUE]) : 0, 0, 1)"
)

# AOD 省電策略：常亮模式只保留時間（數字或指針），隱藏 AM/PM、錶盤刻度與所有複雜功能，
# 以降低 OLED 亮像素比例。設為 False 可恢復 AOD 顯示複雜功能與 AM/PM。
AOD_TIME_ONLY = True

# ABW 類比秒針平滑掃動頻率（WFF 允許 2 / 5 / 10 / 15 / SYNC_TO_DEVICE），越低越省電
SECOND_HAND_SWEEP_HZ = "5"

# ABW 指針已裁切為緊貼內容的小圖：(x, y, width, height)，旋轉中心維持在錶盤中心 (225, 225)
HAND_BOXES = {
    "abw_hand_hour": (211, 110, 28, 136),
    "abw_hand_hour_aod": (212, 110, 26, 132),
    "abw_hand_minute": (218, 60, 14, 186),
    "abw_hand_minute_aod": (216, 62, 18, 180),
    "abw_hand_second": (216, 44, 18, 218),
}


def hand_attrs(resource: str) -> str:
    x, y, w, h = HAND_BOXES[resource]
    pivot_x = (CX - x) / w
    pivot_y = (CY - y) / h
    return (
        f'resource="{resource}" x="{x}" y="{y}" width="{w}" height="{h}" '
        f'pivotX="{pivot_x:.6g}" pivotY="{pivot_y:.6g}"'
    )


AOD_AMPM_ALPHA = "0" if AOD_TIME_ONLY else "110"

COLOR_OPTIONS = [
    ("0", "color_cyan", "#81C7D4"),
    ("1", "color_white", "#FFFFFF"),
    ("2", "color_amber", "#FFB74D"),
    ("3", "color_emerald", "#5DAC81"),
    ("4", "color_coral", "#EF6C57"),
    ("5", "color_lavender", "#B39DDB"),
]

# Size presets: (option_id, capsule_bg_thickness, icon_size, inner_text_size, pill_text_size, long_text_size, dot_diameter, shortcut_bg, shortcut_icon)
SIZE_PRESETS = [
    ("0", 16, 18, 16, 17, 15, 11, 34, 20),  # Compact
    ("1", 20, 22, 19, 19, 17, 13, 38, 24),  # Standard
    ("2", 24, 26, 22, 21, 19, 15, 42, 28),  # Large
]


@dataclass(frozen=True)
class ArcSlotSpec:
    slot_id: int
    display_name: str
    comment: str
    bound_start: int
    bound_end: int
    bound_dir: str
    icon_angle: float
    arc_start: int
    arc_end: int
    arc_dir: str
    text_start: int
    text_end: int
    text_dir: str
    long_start: int
    long_end: int
    long_dir: str
    shortcut_angle: float


ARC_SLOTS = [
    ArcSlotSpec(
        slot_id=3,
        display_name="slot_top_right_name",
        comment="右上錶圈弧形插槽（順時針，支援自動依數據類型切換樣式）",
        bound_start=8,
        bound_end=80,
        bound_dir="CLOCKWISE",
        icon_angle=12,
        arc_start=22,
        arc_end=74,
        arc_dir="CLOCKWISE",
        text_start=20,
        text_end=76,
        text_dir="CLOCKWISE",
        long_start=20,
        long_end=78,
        long_dir="CLOCKWISE",
        shortcut_angle=45,
    ),
    ArcSlotSpec(
        slot_id=4,
        display_name="slot_bottom_right_name",
        comment="右下錶圈弧形插槽（底部文字逆時針正向閱讀）",
        bound_start=172,
        bound_end=100,
        bound_dir="COUNTER_CLOCKWISE",
        icon_angle=102,
        arc_start=112,
        arc_end=164,
        arc_dir="CLOCKWISE",
        text_start=166,
        text_end=110,
        text_dir="COUNTER_CLOCKWISE",
        long_start=168,
        long_end=110,
        long_dir="COUNTER_CLOCKWISE",
        shortcut_angle=135,
    ),
    ArcSlotSpec(
        slot_id=5,
        display_name="slot_bottom_left_name",
        comment="左下錶圈弧形插槽（底部文字逆時針正向閱讀，適合三項數據或進度條）",
        bound_start=260,
        bound_end=188,
        bound_dir="COUNTER_CLOCKWISE",
        icon_angle=258,
        arc_start=248,
        arc_end=196,
        arc_dir="COUNTER_CLOCKWISE",
        text_start=250,
        text_end=194,
        text_dir="COUNTER_CLOCKWISE",
        long_start=250,
        long_end=192,
        long_dir="COUNTER_CLOCKWISE",
        shortcut_angle=225,
    ),
    ArcSlotSpec(
        slot_id=6,
        display_name="slot_top_left_name",
        comment="左上錶圈弧形插槽（順時針，內圈寬角度文字避免裁切）",
        bound_start=280,
        bound_end=352,
        bound_dir="CLOCKWISE",
        icon_angle=282,
        arc_start=292,
        arc_end=344,
        arc_dir="CLOCKWISE",
        text_start=290,
        text_end=346,
        text_dir="CLOCKWISE",
        long_start=290,
        long_end=348,
        long_dir="CLOCKWISE",
        shortcut_angle=315,
    ),
]


def polar_xy(angle_deg: float, radius: float, size: int) -> tuple[int, int]:
    rad = math.radians(angle_deg)
    cx = CX + radius * math.sin(rad)
    cy = CY - radius * math.cos(rad)
    return round(cx - size / 2), round(cy - size / 2)


def linear_gradient_coords(start_angle: float, end_angle: float, radius: float) -> tuple[int, int, int, int]:
    s_rad = math.radians(start_angle)
    e_rad = math.radians(end_angle)
    return (
        round(CX + radius * math.sin(s_rad)),
        round(CY - radius * math.cos(s_rad)),
        round(CX + radius * math.sin(e_rad)),
        round(CY - radius * math.cos(e_rad)),
    )


def render_color_options(indent: str) -> str:
    return "\n".join(
        f'{indent}<ColorOption id="{cid}" displayName="{name}" colors="{hex_color}" />'
        for cid, name, hex_color in COLOR_OPTIONS
    )


def render_user_configurations(is_wff4: bool) -> str:
    if is_wff4:
        bg_cfg = (
            '        <!-- 背景照片（WFF v4 原生相簿上傳與裁切編輯，支援多張點擊切換） -->\n'
            '        <PhotosConfiguration id="background_photo" configType="MULTIPLE" displayName="bg_photo_config_name" />'
        )
    else:
        bg_cfg = (
            '        <!-- 背景風格（WFF v1 向下相容內建深色背景） -->\n'
            '        <ListConfiguration id="background_style" displayName="bg_style_config_name" defaultValue="0">\n'
            '            <ListOption id="0" displayName="bg_style_black" />\n'
            '            <ListOption id="1" displayName="bg_style_navy" />\n'
            '            <ListOption id="2" displayName="bg_style_forest" />\n'
            '            <ListOption id="3" displayName="bg_style_plum" />\n'
            '        </ListConfiguration>'
        )

    return f"""    <UserConfigurations>
{bg_cfg}

        <ListConfiguration id="clock_style" displayName="style_config_name" defaultValue="0">
            <ListOption id="0" displayName="style_tk_name" icon="style_icon_tk" />
            <ListOption id="1" displayName="style_abw_name" icon="style_icon_abw" />
            <ListOption id="2" displayName="style_pp_name" icon="style_icon_pp" />
        </ListConfiguration>

        <ColorConfiguration id="clock_color" displayName="clock_color_config_name" defaultValue="0">
{render_color_options('            ')}
        </ColorConfiguration>

        <ColorConfiguration id="complication_color" displayName="complication_color_config_name" defaultValue="0">
{render_color_options('            ')}
        </ColorConfiguration>

        <ListConfiguration id="complication_size" displayName="complication_size_config_name" defaultValue="1">
            <ListOption id="0" displayName="complication_size_compact" />
            <ListOption id="1" displayName="complication_size_standard" />
            <ListOption id="2" displayName="complication_size_large" />
        </ListConfiguration>

        <ListConfiguration id="complication_style" displayName="complication_style_config_name" defaultValue="0">
            <ListOption id="0" displayName="complication_style_auto" />
            <ListOption id="1" displayName="complication_style_gradient" />
            <ListOption id="2" displayName="complication_style_segmented" />
            <ListOption id="3" displayName="complication_style_rating" />
        </ListConfiguration>
    </UserConfigurations>"""


def render_bitmap_fonts() -> str:
    tk_chars = "\n".join(
        f'            <Character name="{i}" resource="tk_{i}" width="91" height="128" />'
        for i in range(10)
    ) + '\n            <Character name=":" resource="tk_cl" width="53" height="128" />'
    pp_u_chars = "\n".join(
        f'            <Character name="{i}" resource="pp_{i}_u" width="108" height="72" />'
        for i in range(10)
    )
    pp_d_chars = "\n".join(
        f'            <Character name="{i}" resource="pp_{i}_d" width="108" height="72" />'
        for i in range(10)
    )
    pp_u_aod_chars = "\n".join(
        f'            <Character name="{i}" resource="pp_{i}_u_aod" width="108" height="72" />'
        for i in range(10)
    )
    pp_d_aod_chars = "\n".join(
        f'            <Character name="{i}" resource="pp_{i}_d_aod" width="108" height="72" />'
        for i in range(10)
    )
    return f"""    <!-- 離線光柵化高解析度數字字型，確保 Wear OS 全版本相容 -->
    <BitmapFonts>
        <BitmapFont name="tk_font">
{tk_chars}
        </BitmapFont>

        <BitmapFont name="pp_upper_font">
{pp_u_chars}
        </BitmapFont>

        <BitmapFont name="pp_lower_font">
{pp_d_chars}
        </BitmapFont>

        <!-- PP AOD 專用：僅保留白色數字筆畫（去除灰色翻頁卡片），大幅降低常亮模式亮像素 -->
        <BitmapFont name="pp_upper_aod_font">
{pp_u_aod_chars}
        </BitmapFont>

        <BitmapFont name="pp_lower_aod_font">
{pp_d_aod_chars}
        </BitmapFont>
    </BitmapFonts>"""


def render_background_layer(is_wff4: bool) -> str:
    if is_wff4:
        return """        <!-- 背景照片圖層（互動模式顯示使用者相簿照片並疊加暗角以維持時鐘可讀性；AOD 自動隱藏防烙印） -->
        <PartImage x="0" y="0" width="450" height="450">
            <Variant mode="AMBIENT" target="alpha" value="0" />
            <Photos source="[CONFIGURATION.background_photo]" change="TAP" defaultImageResource="bg_default_black" />
        </PartImage>
        <PartDraw x="0" y="0" width="450" height="450">
            <Variant mode="AMBIENT" target="alpha" value="0" />
            <Ellipse x="0" y="0" width="450" height="450">
                <Fill color="#44000000">
                    <RadialGradient centerX="225" centerY="225" radius="225" colors="#24000000 #78000000" positions="0.45 1.0" />
                </Fill>
            </Ellipse>
        </PartDraw>"""
    else:
        return """        <!-- 背景風格圖層（WFF v1 內建深色漸層底圖；AOD 自動隱藏為純黑防烙印） -->
        <ListConfiguration id="background_style">
            <ListOption id="0">
                <Group name="bg_black" x="0" y="0" width="1" height="1" />
            </ListOption>
            <ListOption id="1">
                <PartDraw x="0" y="0" width="450" height="450">
                    <Variant mode="AMBIENT" target="alpha" value="0" />
                    <Ellipse x="0" y="0" width="450" height="450">
                        <Fill color="#FF0B192C">
                            <RadialGradient centerX="225" centerY="225" radius="225" colors="#FF162F4D #FF050B14" positions="0.0 1.0" />
                        </Fill>
                    </Ellipse>
                </PartDraw>
            </ListOption>
            <ListOption id="2">
                <PartDraw x="0" y="0" width="450" height="450">
                    <Variant mode="AMBIENT" target="alpha" value="0" />
                    <Ellipse x="0" y="0" width="450" height="450">
                        <Fill color="#FF0C221A">
                            <RadialGradient centerX="225" centerY="225" radius="225" colors="#FF163D2E #FF050F0B" positions="0.0 1.0" />
                        </Fill>
                    </Ellipse>
                </PartDraw>
            </ListOption>
            <ListOption id="3">
                <PartDraw x="0" y="0" width="450" height="450">
                    <Variant mode="AMBIENT" target="alpha" value="0" />
                    <Ellipse x="0" y="0" width="450" height="450">
                        <Fill color="#FF1F122B">
                            <RadialGradient centerX="225" centerY="225" radius="225" colors="#FF36204A #FF0C0712" positions="0.0 1.0" />
                        </Fill>
                    </Ellipse>
                </PartDraw>
            </ListOption>
        </ListConfiguration>"""


def render_clock_styles() -> str:
    return f"""        <!-- 三款錶盤主體（隨 clock_style 切換，色彩由獨立 clock_color 控制） -->
        <ListConfiguration id="clock_style">

            <!-- 1. TK 數位錶盤 -->
            <ListOption id="0">
                <DigitalClock x="0" y="0" width="450" height="450">
                    <TimeText
                        x="25"
                        y="171"
                        width="400"
                        height="108"
                        format="hh:mm"
                        hourFormat="SYNC_TO_DEVICE"
                        align="CENTER">
                        <Variant mode="AMBIENT" target="alpha" value="150" />
                        <BitmapFont
                            family="tk_font"
                            size="106"
                            color="[CONFIGURATION.clock_color]" />
                    </TimeText>

                    <!-- 秒數（互動模式顯示，AOD 自動隱藏以節電） -->
                    <TimeText
                        x="175"
                        y="286"
                        width="100"
                        height="30"
                        format="ss"
                        align="CENTER">
                        <Variant mode="AMBIENT" target="alpha" value="0" />
                        <Font
                            family="SYNC_TO_DEVICE"
                            size="22"
                            weight="MEDIUM"
                            color="#CCFFFFFF" />
                    </TimeText>
                </DigitalClock>

                <!-- 12 小時制 AM / PM 標記 -->
                <Condition>
                    <Expressions>
                        <Expression name="is_12h_am">([IS_24_HOUR_MODE] == 0) &amp;&amp; ([AMPM_STATE] == 0)</Expression>
                        <Expression name="is_12h_pm">([IS_24_HOUR_MODE] == 0) &amp;&amp; ([AMPM_STATE] == 1)</Expression>
                    </Expressions>
                    <Compare expression="is_12h_am">
                        <PartImage x="200" y="138" width="50" height="24" tintColor="[CONFIGURATION.clock_color]" alpha="210">
                            <Variant mode="AMBIENT" target="alpha" value="{AOD_AMPM_ALPHA}" />
                            <Image resource="tk_am" />
                        </PartImage>
                    </Compare>
                    <Compare expression="is_12h_pm">
                        <PartImage x="200" y="138" width="50" height="24" tintColor="[CONFIGURATION.clock_color]" alpha="210">
                            <Variant mode="AMBIENT" target="alpha" value="{AOD_AMPM_ALPHA}" />
                            <Image resource="tk_pm" />
                        </PartImage>
                    </Compare>
                </Condition>
            </ListOption>

            <!-- 2. ABW 經典類比錶盤（互動暖黃底板 + 秒針套用 clock_color；AOD 僅保留時針與分針） -->
            <ListOption id="1">
                <PartImage x="0" y="0" width="450" height="450">
                    <Variant mode="AMBIENT" target="alpha" value="0" />
                    <Image resource="abw_dial_bg" />
                </PartImage>

                <Group name="abw_numerals_active" x="0" y="0" width="450" height="450">
                    <Variant mode="AMBIENT" target="alpha" value="0" />
                    <PartImage x="198" y="34" width="54" height="50"><Image resource="abw_12" /></PartImage>
                    <PartImage x="366" y="200" width="54" height="50"><Image resource="abw_3" /></PartImage>
                    <PartImage x="198" y="366" width="54" height="50"><Image resource="abw_6" /></PartImage>
                    <PartImage x="30" y="200" width="54" height="50"><Image resource="abw_9" /></PartImage>
                </Group>

                <AnalogClock x="0" y="0" width="450" height="450">
                    <HourHand {hand_attrs("abw_hand_hour")}>
                        <Variant mode="AMBIENT" target="alpha" value="0" />
                    </HourHand>
                    <HourHand {hand_attrs("abw_hand_hour_aod")} alpha="0" tintColor="[CONFIGURATION.clock_color]">
                        <Variant mode="AMBIENT" target="alpha" value="255" />
                    </HourHand>

                    <MinuteHand {hand_attrs("abw_hand_minute")}>
                        <Variant mode="AMBIENT" target="alpha" value="0" />
                    </MinuteHand>
                    <MinuteHand {hand_attrs("abw_hand_minute_aod")} alpha="0" tintColor="[CONFIGURATION.clock_color]">
                        <Variant mode="AMBIENT" target="alpha" value="255" />
                    </MinuteHand>

                    <SecondHand {hand_attrs("abw_hand_second")} tintColor="[CONFIGURATION.clock_color]">
                        <Sweep frequency="{SECOND_HAND_SWEEP_HZ}" />
                        <Variant mode="AMBIENT" target="alpha" value="0" />
                    </SecondHand>
                </AnalogClock>
            </ListOption>

            <!-- 3. PP 經典翻頁錶盤（支援 clock_color 著色；AOD 切換為無卡片的純數字字型） -->
            <ListOption id="2">
                <Group name="pp_flip_group" x="0" y="0" width="450" height="450">
                    <Variant mode="AMBIENT" target="alpha" value="0" />

                    <DigitalClock x="0" y="0" width="450" height="450">
                        <TimeText x="36" y="167" width="174" height="56" format="hh" hourFormat="SYNC_TO_DEVICE" align="CENTER">
                            <BitmapFont family="pp_upper_font" size="56" color="[CONFIGURATION.clock_color]" />
                        </TimeText>
                        <TimeText x="36" y="226" width="174" height="56" format="hh" hourFormat="SYNC_TO_DEVICE" align="CENTER">
                            <BitmapFont family="pp_lower_font" size="56" color="[CONFIGURATION.clock_color]" />
                        </TimeText>
                        <TimeText x="240" y="167" width="174" height="56" format="mm" align="CENTER">
                            <BitmapFont family="pp_upper_font" size="56" color="[CONFIGURATION.clock_color]" />
                        </TimeText>
                        <TimeText x="240" y="226" width="174" height="56" format="mm" align="CENTER">
                            <BitmapFont family="pp_lower_font" size="56" color="[CONFIGURATION.clock_color]" />
                        </TimeText>
                    </DigitalClock>

                    <PartImage x="213" y="192" width="24" height="66" tintColor="[CONFIGURATION.clock_color]">
                        <Image resource="pp_cl" />
                    </PartImage>
                </Group>

                <Group name="pp_flip_group_aod" x="0" y="0" width="450" height="450" alpha="0">
                    <Variant mode="AMBIENT" target="alpha" value="150" />

                    <DigitalClock x="0" y="0" width="450" height="450">
                        <TimeText x="36" y="167" width="174" height="56" format="hh" hourFormat="SYNC_TO_DEVICE" align="CENTER">
                            <BitmapFont family="pp_upper_aod_font" size="56" color="[CONFIGURATION.clock_color]" />
                        </TimeText>
                        <TimeText x="36" y="226" width="174" height="56" format="hh" hourFormat="SYNC_TO_DEVICE" align="CENTER">
                            <BitmapFont family="pp_lower_aod_font" size="56" color="[CONFIGURATION.clock_color]" />
                        </TimeText>
                        <TimeText x="240" y="167" width="174" height="56" format="mm" align="CENTER">
                            <BitmapFont family="pp_upper_aod_font" size="56" color="[CONFIGURATION.clock_color]" />
                        </TimeText>
                        <TimeText x="240" y="226" width="174" height="56" format="mm" align="CENTER">
                            <BitmapFont family="pp_lower_aod_font" size="56" color="[CONFIGURATION.clock_color]" />
                        </TimeText>
                    </DigitalClock>

                    <PartImage x="213" y="192" width="24" height="66" tintColor="[CONFIGURATION.clock_color]">
                        <Image resource="pp_cl" />
                    </PartImage>
                </Group>

                <Condition>
                    <Expressions>
                        <Expression name="pp_12h_am">([IS_24_HOUR_MODE] == 0) &amp;&amp; ([AMPM_STATE] == 0)</Expression>
                        <Expression name="pp_12h_pm">([IS_24_HOUR_MODE] == 0) &amp;&amp; ([AMPM_STATE] == 1)</Expression>
                    </Expressions>
                    <Compare expression="pp_12h_am">
                        <PartImage x="198" y="138" width="54" height="24" alpha="220" tintColor="[CONFIGURATION.clock_color]">
                            <Variant mode="AMBIENT" target="alpha" value="{AOD_AMPM_ALPHA}" />
                            <Image resource="pp_am" />
                        </PartImage>
                    </Compare>
                    <Compare expression="pp_12h_pm">
                        <PartImage x="198" y="138" width="54" height="24" alpha="220" tintColor="[CONFIGURATION.clock_color]">
                            <Variant mode="AMBIENT" target="alpha" value="{AOD_AMPM_ALPHA}" />
                            <Image resource="pp_pm" />
                        </PartImage>
                    </Compare>
                </Condition>
            </ListOption>
        </ListConfiguration>"""


def render_capsule_slot(
    slot_id: int,
    display_name: str,
    x: int,
    y: int,
    w: int,
    h: int,
    default_provider: str,
    default_type: str,
    is_wff4: bool,
) -> str:
    supported = (
        "SHORT_TEXT LONG_TEXT RANGED_VALUE GOAL_PROGRESS MONOCHROMATIC_IMAGE SMALL_IMAGE EMPTY"
        if is_wff4
        else "SHORT_TEXT LONG_TEXT RANGED_VALUE MONOCHROMATIC_IMAGE SMALL_IMAGE EMPTY"
    )
    radius = h // 2
    bar_x = 28
    bar_w = w - 56

    def render_progress_complication(comp_type: str, ratio_expr: str) -> str:
        return f"""            <Complication type="{comp_type}">
                <PartDraw x="0" y="0" width="{w}" height="{h}">
                    <Variant mode="AMBIENT" target="alpha" value="0" />
                    <RoundRectangle x="0" y="0" width="{w}" height="{h}" cornerRadiusX="{radius}" cornerRadiusY="{radius}">
                        <Fill color="#88121418" />
                    </RoundRectangle>
                    <RoundRectangle x="{bar_x}" y="{h - 7}" width="{bar_w}" height="3.5" cornerRadiusX="1.75" cornerRadiusY="1.75">
                        <Fill color="#38FFFFFF" />
                    </RoundRectangle>
                    <RoundRectangle x="{bar_x}" y="{h - 7}" width="{bar_w}" height="3.5" cornerRadiusX="1.75" cornerRadiusY="1.75">
                        <Transform target="width" value="{bar_w} * {ratio_expr}" />
                        <Fill color="[CONFIGURATION.complication_color]" />
                    </RoundRectangle>
                </PartDraw>
                <ListConfiguration id="complication_size">
                    <ListOption id="0">
                        <PartImage x="14" y="8" width="18" height="18" tintColor="[CONFIGURATION.complication_color]">
                            <Variant mode="AMBIENT" target="alpha" value="140" />
                            <Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]" />
                        </PartImage>
                        <PartText x="36" y="2" width="{w - 72}" height="26">
                            <Variant mode="AMBIENT" target="alpha" value="160" />
                            <Text align="CENTER" ellipsis="TRUE">
                                <Font family="SYNC_TO_DEVICE" size="17" weight="MEDIUM" color="#FFE8EAED">
                                    <Template>%s<Parameter expression="[COMPLICATION.TEXT]" /></Template>
                                </Font>
                            </Text>
                        </PartText>
                    </ListOption>
                    <ListOption id="1">
                        <PartImage x="14" y="7" width="20" height="20" tintColor="[CONFIGURATION.complication_color]">
                            <Variant mode="AMBIENT" target="alpha" value="140" />
                            <Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]" />
                        </PartImage>
                        <PartText x="38" y="1" width="{w - 76}" height="28">
                            <Variant mode="AMBIENT" target="alpha" value="160" />
                            <Text align="CENTER" ellipsis="TRUE">
                                <Font family="SYNC_TO_DEVICE" size="19" weight="MEDIUM" color="#FFE8EAED">
                                    <Template>%s<Parameter expression="[COMPLICATION.TEXT]" /></Template>
                                </Font>
                            </Text>
                        </PartText>
                    </ListOption>
                    <ListOption id="2">
                        <PartImage x="12" y="5" width="24" height="24" tintColor="[CONFIGURATION.complication_color]">
                            <Variant mode="AMBIENT" target="alpha" value="140" />
                            <Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]" />
                        </PartImage>
                        <PartText x="40" y="0" width="{w - 80}" height="29">
                            <Variant mode="AMBIENT" target="alpha" value="160" />
                            <Text align="CENTER" ellipsis="TRUE">
                                <Font family="SYNC_TO_DEVICE" size="21" weight="SEMI_BOLD" color="#FFE8EAED">
                                    <Template>%s<Parameter expression="[COMPLICATION.TEXT]" /></Template>
                                </Font>
                            </Text>
                        </PartText>
                    </ListOption>
                </ListConfiguration>
            </Complication>"""

    goal_block = f"\n\n{render_progress_complication('GOAL_PROGRESS', GOAL_RATIO)}" if is_wff4 else ""
    cx_icon = (w - h) // 2

    return f"""        <!-- 寬膠囊複雜功能插槽 (slotId={slot_id}) -->
        <ComplicationSlot
            x="{x}"
            y="{y}"
            width="{w}"
            height="{h}"
            slotId="{slot_id}"
            displayName="{display_name}"
            supportedTypes="{supported}">
            <BoundingRoundBox x="0" y="0" width="{w}" height="{h}" cornerRadius="{radius}" />
            <DefaultProviderPolicy
                defaultSystemProvider="{default_provider}"
                defaultSystemProviderType="{default_type}" />

            <Complication type="SHORT_TEXT">
                <PartDraw x="0" y="0" width="{w}" height="{h}">
                    <Variant mode="AMBIENT" target="alpha" value="0" />
                    <RoundRectangle x="0" y="0" width="{w}" height="{h}" cornerRadiusX="{radius}" cornerRadiusY="{radius}">
                        <Fill color="#88121418" />
                    </RoundRectangle>
                </PartDraw>
                <ListConfiguration id="complication_size">
                    <ListOption id="0">
                        <PartImage x="14" y="{(h - 18) // 2}" width="18" height="18" tintColor="[CONFIGURATION.complication_color]">
                            <Variant mode="AMBIENT" target="alpha" value="140" />
                            <Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]" />
                        </PartImage>
                        <PartText x="36" y="4" width="{w - 72}" height="{h - 8}">
                            <Variant mode="AMBIENT" target="alpha" value="160" />
                            <Text align="CENTER" ellipsis="TRUE">
                                <Font family="SYNC_TO_DEVICE" size="18" weight="MEDIUM" color="#FFE8EAED">
                                    <Template>%s<Parameter expression="[COMPLICATION.TEXT]" /></Template>
                                </Font>
                            </Text>
                        </PartText>
                    </ListOption>
                    <ListOption id="1">
                        <PartImage x="14" y="{(h - 20) // 2}" width="20" height="20" tintColor="[CONFIGURATION.complication_color]">
                            <Variant mode="AMBIENT" target="alpha" value="140" />
                            <Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]" />
                        </PartImage>
                        <PartText x="38" y="3" width="{w - 76}" height="{h - 6}">
                            <Variant mode="AMBIENT" target="alpha" value="160" />
                            <Text align="CENTER" ellipsis="TRUE">
                                <Font family="SYNC_TO_DEVICE" size="20" weight="MEDIUM" color="#FFE8EAED">
                                    <Template>%s<Parameter expression="[COMPLICATION.TEXT]" /></Template>
                                </Font>
                            </Text>
                        </PartText>
                    </ListOption>
                    <ListOption id="2">
                        <PartImage x="12" y="{(h - 24) // 2}" width="24" height="24" tintColor="[CONFIGURATION.complication_color]">
                            <Variant mode="AMBIENT" target="alpha" value="140" />
                            <Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]" />
                        </PartImage>
                        <PartText x="40" y="2" width="{w - 80}" height="{h - 4}">
                            <Variant mode="AMBIENT" target="alpha" value="160" />
                            <Text align="CENTER" ellipsis="TRUE">
                                <Font family="SYNC_TO_DEVICE" size="22" weight="SEMI_BOLD" color="#FFE8EAED">
                                    <Template>%s<Parameter expression="[COMPLICATION.TEXT]" /></Template>
                                </Font>
                            </Text>
                        </PartText>
                    </ListOption>
                </ListConfiguration>
            </Complication>

            <Complication type="LONG_TEXT">
                <PartDraw x="0" y="0" width="{w}" height="{h}">
                    <Variant mode="AMBIENT" target="alpha" value="0" />
                    <RoundRectangle x="0" y="0" width="{w}" height="{h}" cornerRadiusX="{radius}" cornerRadiusY="{radius}">
                        <Fill color="#88121418" />
                    </RoundRectangle>
                </PartDraw>
                <PartImage x="14" y="{(h - 20) // 2}" width="20" height="20" tintColor="[CONFIGURATION.complication_color]">
                    <Variant mode="AMBIENT" target="alpha" value="140" />
                    <Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]" />
                </PartImage>
                <PartText x="40" y="4" width="{w - 54}" height="{h - 8}">
                    <Variant mode="AMBIENT" target="alpha" value="160" />
                    <Text align="START" ellipsis="TRUE">
                        <Font family="SYNC_TO_DEVICE" size="18" weight="MEDIUM" color="#FFE8EAED">
                            <Template>%s<Parameter expression="[COMPLICATION.TEXT]" /></Template>
                        </Font>
                    </Text>
                </PartText>
            </Complication>

{render_progress_complication('RANGED_VALUE', RANGED_RATIO)}{goal_block}

            <Complication type="MONOCHROMATIC_IMAGE">
                <PartDraw x="{cx_icon}" y="0" width="{h}" height="{h}">
                    <Variant mode="AMBIENT" target="alpha" value="0" />
                    <Ellipse x="0" y="0" width="{h}" height="{h}"><Fill color="#88121418" /></Ellipse>
                </PartDraw>
                <PartImage x="{cx_icon + (h - 22) // 2}" y="{(h - 22) // 2}" width="22" height="22" tintColor="[CONFIGURATION.complication_color]">
                    <Variant mode="AMBIENT" target="alpha" value="140" />
                    <Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]" />
                </PartImage>
            </Complication>

            <Complication type="SMALL_IMAGE">
                <PartDraw x="{cx_icon}" y="0" width="{h}" height="{h}">
                    <Variant mode="AMBIENT" target="alpha" value="0" />
                    <Ellipse x="0" y="0" width="{h}" height="{h}"><Fill color="#88121418" /></Ellipse>
                </PartDraw>
                <PartImage x="{cx_icon + (h - 22) // 2}" y="{(h - 22) // 2}" width="22" height="22">
                    <Variant mode="AMBIENT" target="alpha" value="140" />
                    <Image resource="[COMPLICATION.SMALL_IMAGE]" />
                </PartImage>
            </Complication>
        </ComplicationSlot>"""


def render_arc_visual_gradient(slot: ArcSlotSpec, ratio_expr: str) -> str:
    span = slot.arc_end - slot.arc_start  # signed: +52 for CW, -52 for CCW
    end_expr = f"{slot.arc_start} + ({span}) * {ratio_expr}"
    gx1, gy1, gx2, gy2 = linear_gradient_coords(slot.arc_start, slot.arc_end, 207)
    return f"""                        <!-- 1. 漸層進度條 -->
                        <PartDraw x="0" y="0" width="450" height="450">
                            <Variant mode="AMBIENT" target="alpha" value="95" />
                            <Arc centerX="225" centerY="225" width="414" height="414" startAngle="{slot.arc_start}" endAngle="{slot.arc_end}" direction="{slot.arc_dir}">
                                <Stroke color="#36FFFFFF" thickness="11" cap="ROUND" />
                            </Arc>
                        </PartDraw>
                        <PartDraw x="0" y="0" width="450" height="450" tintColor="[CONFIGURATION.complication_color]">
                            <Variant mode="AMBIENT" target="alpha" value="150" />
                            <Arc centerX="225" centerY="225" width="414" height="414" startAngle="{slot.arc_start}" endAngle="{slot.arc_end}" direction="{slot.arc_dir}">
                                <Transform target="endAngle" value="{end_expr}" />
                                <Stroke color="#FFFFFFFF" thickness="11" cap="ROUND">
                                    <LinearGradient startX="{gx1}" startY="{gy1}" endX="{gx2}" endY="{gy2}" colors="#66FFFFFF #FFFFFFFF" positions="0.0 1.0" />
                                </Stroke>
                            </Arc>
                        </PartDraw>"""


def render_arc_visual_segmented(slot: ArcSlotSpec, ratio_expr: str) -> str:
    span = slot.arc_end - slot.arc_start
    end_expr = f"{slot.arc_start} + ({span}) * {ratio_expr}"
    return f"""                        <!-- 2. 百分比分段刻度 -->
                        <PartDraw x="0" y="0" width="450" height="450">
                            <Variant mode="AMBIENT" target="alpha" value="100" />
                            <Arc centerX="225" centerY="225" width="414" height="414" startAngle="{slot.arc_start}" endAngle="{slot.arc_end}" direction="{slot.arc_dir}">
                                <Stroke color="#38FFFFFF" thickness="13" cap="BUTT" dashIntervals="4 5" />
                            </Arc>
                            <Arc centerX="225" centerY="225" width="414" height="414" startAngle="{slot.arc_start}" endAngle="{slot.arc_end}" direction="{slot.arc_dir}">
                                <Transform target="endAngle" value="{end_expr}" />
                                <Stroke color="[CONFIGURATION.complication_color]" thickness="13" cap="BUTT" dashIntervals="4 5" />
                            </Arc>
                        </PartDraw>"""


def render_arc_visual_rating(slot: ArcSlotSpec, ratio_expr: str) -> str:
    span = slot.arc_end - slot.arc_start
    angle_expr = f"{slot.arc_start} + ({span}) * {ratio_expr}"
    return f"""                        <!-- 3. 程度圓點游標 -->
                        <PartDraw x="0" y="0" width="450" height="450">
                            <Variant mode="AMBIENT" target="alpha" value="95" />
                            <Arc centerX="225" centerY="225" width="414" height="414" startAngle="{slot.arc_start}" endAngle="{slot.arc_end}" direction="{slot.arc_dir}">
                                <Stroke color="#4DFFFFFF" thickness="8" cap="ROUND" />
                            </Arc>
                        </PartDraw>
                        <Group name="rating_dot_{slot.slot_id}" x="0" y="0" width="450" height="450" pivotX="0.5" pivotY="0.5">
                            <Transform target="angle" value="{angle_expr}" />
                            <PartDraw x="218" y="11" width="14" height="14">
                                <Variant mode="AMBIENT" target="alpha" value="170" />
                                <Ellipse x="0" y="0" width="14" height="14">
                                    <Fill color="[CONFIGURATION.complication_color]" />
                                </Ellipse>
                                <Ellipse x="3" y="3" width="8" height="8">
                                    <Fill color="#FFFFFFFF" />
                                </Ellipse>
                            </PartDraw>
                        </Group>"""


def render_arc_progress_complication(slot: ArcSlotSpec, comp_type: str, ratio_expr: str, is_wff4: bool) -> str:
    grad = render_arc_visual_gradient(slot, ratio_expr)
    seg = render_arc_visual_segmented(slot, ratio_expr)
    rating = render_arc_visual_rating(slot, ratio_expr)

    if comp_type == "GOAL_PROGRESS":
        auto_block = grad
    elif is_wff4:
        # WFF v4: auto-detect RATING vs Percentage/Ranged!
        auto_block = f"""                        <Condition>
                            <Expressions>
                                <Expression name="is_rating_{slot.slot_id}">[COMPLICATION.RANGED_VALUE_TYPE] == "RATING"</Expression>
                            </Expressions>
                            <Compare expression="is_rating_{slot.slot_id}">
{rating}
                            </Compare>
                            <Default>
{seg}
                            </Default>
                        </Condition>"""
    else:
        # WFF v1: default to clean gradient bar, user can override to segmented or rating dot
        auto_block = grad

    size_options = []
    for opt_id, bg_thick, icon_sz, inner_font, _pill_font, _long_font, _dot, _sbg, _sicon in SIZE_PRESETS:
        ix, iy = polar_xy(slot.icon_angle, 207, icon_sz)
        size_options.append(f"""                    <ListOption id="{opt_id}">
                        <PartDraw x="0" y="0" width="450" height="450">
                            <Variant mode="AMBIENT" target="alpha" value="0" />
                            <Arc centerX="225" centerY="225" width="414" height="414" startAngle="{slot.arc_start}" endAngle="{slot.arc_end}" direction="{slot.arc_dir}">
                                <Stroke color="#72121418" thickness="{bg_thick}" cap="ROUND" />
                            </Arc>
                        </PartDraw>
                        <PartImage x="{ix}" y="{iy}" width="{icon_sz}" height="{icon_sz}" tintColor="[CONFIGURATION.complication_color]">
                            <Variant mode="AMBIENT" target="alpha" value="145" />
                            <Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]" />
                        </PartImage>
                        <PartText x="0" y="0" width="450" height="450">
                            <Variant mode="AMBIENT" target="alpha" value="160" />
                            <TextCircular centerX="225" centerY="225" width="358" height="358" startAngle="{slot.text_start}" endAngle="{slot.text_end}" direction="{slot.text_dir}" align="CENTER" ellipsis="TRUE">
                                <Font family="SYNC_TO_DEVICE" size="{inner_font}" weight="SEMI_BOLD" color="#FFF4F6F8">
                                    <Template>%s<Parameter expression="[COMPLICATION.TEXT]" /></Template>
                                </Font>
                            </TextCircular>
                        </PartText>
                    </ListOption>""")

    return f"""            <Complication type="{comp_type}">
                <ListConfiguration id="complication_size">
{chr(10).join(size_options)}
                </ListConfiguration>

                <ListConfiguration id="complication_style">
                    <ListOption id="0">
{auto_block}
                    </ListOption>
                    <ListOption id="1">
{grad}
                    </ListOption>
                    <ListOption id="2">
{seg}
                    </ListOption>
                    <ListOption id="3">
{rating}
                    </ListOption>
                </ListConfiguration>
            </Complication>"""


def render_arc_slot(slot: ArcSlotSpec, is_wff4: bool) -> str:
    supported = (
        "GOAL_PROGRESS RANGED_VALUE SHORT_TEXT LONG_TEXT MONOCHROMATIC_IMAGE SMALL_IMAGE EMPTY"
        if is_wff4
        else "RANGED_VALUE SHORT_TEXT LONG_TEXT MONOCHROMATIC_IMAGE SMALL_IMAGE EMPTY"
    )

    short_size_opts = []
    long_size_opts = []
    mono_size_opts = []
    small_size_opts = []

    for opt_id, bg_thick, icon_sz, _inner_font, pill_font, long_font, _dot, sbg, sicon in SIZE_PRESETS:
        ix, iy = polar_xy(slot.icon_angle, 204, icon_sz)
        pill_thick = bg_thick + 6
        short_size_opts.append(f"""                    <ListOption id="{opt_id}">
                        <PartDraw x="0" y="0" width="450" height="450">
                            <Variant mode="AMBIENT" target="alpha" value="0" />
                            <Arc centerX="225" centerY="225" width="408" height="408" startAngle="{slot.arc_start}" endAngle="{slot.arc_end}" direction="{slot.arc_dir}">
                                <Stroke color="#88121418" thickness="{pill_thick}" cap="ROUND" />
                            </Arc>
                        </PartDraw>
                        <PartImage x="{ix}" y="{iy}" width="{icon_sz}" height="{icon_sz}" tintColor="[CONFIGURATION.complication_color]">
                            <Variant mode="AMBIENT" target="alpha" value="145" />
                            <Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]" />
                        </PartImage>
                        <PartText x="0" y="0" width="450" height="450">
                            <Variant mode="AMBIENT" target="alpha" value="160" />
                            <TextCircular centerX="225" centerY="225" width="408" height="408" startAngle="{slot.long_start}" endAngle="{slot.long_end}" direction="{slot.long_dir}" align="CENTER" ellipsis="TRUE">
                                <Font family="SYNC_TO_DEVICE" size="{pill_font}" weight="MEDIUM" color="#FFF4F6F8">
                                    <Template>%s<Parameter expression="[COMPLICATION.TEXT]" /></Template>
                                </Font>
                            </TextCircular>
                        </PartText>
                    </ListOption>""")

        long_size_opts.append(f"""                    <ListOption id="{opt_id}">
                        <PartDraw x="0" y="0" width="450" height="450">
                            <Variant mode="AMBIENT" target="alpha" value="0" />
                            <Arc centerX="225" centerY="225" width="408" height="408" startAngle="{slot.arc_start}" endAngle="{slot.arc_end}" direction="{slot.arc_dir}">
                                <Stroke color="#88121418" thickness="{pill_thick}" cap="ROUND" />
                            </Arc>
                        </PartDraw>
                        <PartImage x="{ix}" y="{iy}" width="{icon_sz}" height="{icon_sz}" tintColor="[CONFIGURATION.complication_color]">
                            <Variant mode="AMBIENT" target="alpha" value="145" />
                            <Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]" />
                        </PartImage>
                        <PartText x="0" y="0" width="450" height="450">
                            <Variant mode="AMBIENT" target="alpha" value="160" />
                            <TextCircular centerX="225" centerY="225" width="408" height="408" startAngle="{slot.long_start}" endAngle="{slot.long_end}" direction="{slot.long_dir}" align="CENTER" ellipsis="TRUE">
                                <Font family="SYNC_TO_DEVICE" size="{long_font}" weight="MEDIUM" color="#FFF4F6F8">
                                    <Template>%s<Parameter expression="[COMPLICATION.TEXT]" /></Template>
                                </Font>
                            </TextCircular>
                        </PartText>
                    </ListOption>""")

        bx, by = polar_xy(slot.shortcut_angle, 200, sbg)
        sx, sy = polar_xy(slot.shortcut_angle, 200, sicon)
        mono_size_opts.append(f"""                    <ListOption id="{opt_id}">
                        <PartDraw x="{bx}" y="{by}" width="{sbg}" height="{sbg}">
                            <Variant mode="AMBIENT" target="alpha" value="0" />
                            <Ellipse x="0" y="0" width="{sbg}" height="{sbg}"><Fill color="#99121418" /></Ellipse>
                        </PartDraw>
                        <PartImage x="{sx}" y="{sy}" width="{sicon}" height="{sicon}" tintColor="[CONFIGURATION.complication_color]">
                            <Variant mode="AMBIENT" target="alpha" value="145" />
                            <Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]" />
                        </PartImage>
                    </ListOption>""")

        small_size_opts.append(f"""                    <ListOption id="{opt_id}">
                        <PartDraw x="{bx}" y="{by}" width="{sbg}" height="{sbg}">
                            <Variant mode="AMBIENT" target="alpha" value="0" />
                            <Ellipse x="0" y="0" width="{sbg}" height="{sbg}"><Fill color="#99121418" /></Ellipse>
                        </PartDraw>
                        <PartImage x="{sx}" y="{sy}" width="{sicon}" height="{sicon}">
                            <Variant mode="AMBIENT" target="alpha" value="145" />
                            <Image resource="[COMPLICATION.SMALL_IMAGE]" />
                        </PartImage>
                    </ListOption>""")

    goal_block = (
        f"\n\n{render_arc_progress_complication(slot, 'GOAL_PROGRESS', GOAL_RATIO, is_wff4)}"
        if is_wff4
        else ""
    )

    return f"""        <!-- {slot.comment} -->
        <ComplicationSlot
            x="0"
            y="0"
            width="450"
            height="450"
            slotId="{slot.slot_id}"
            displayName="{slot.display_name}"
            supportedTypes="{supported}">
            <BoundingArc
                centerX="225"
                centerY="225"
                width="442"
                height="442"
                thickness="44"
                startAngle="{slot.bound_start}"
                endAngle="{slot.bound_end}"
                direction="{slot.bound_dir}"
                isRoundEdge="TRUE" />
            <DefaultProviderPolicy
                defaultSystemProvider="EMPTY"
                defaultSystemProviderType="EMPTY" />

{render_arc_progress_complication(slot, 'RANGED_VALUE', RANGED_RATIO, is_wff4)}{goal_block}

            <Complication type="SHORT_TEXT">
                <ListConfiguration id="complication_size">
{chr(10).join(short_size_opts)}
                </ListConfiguration>
            </Complication>

            <!-- 4. 三項數據／長文字弧形模板（支援 3,457 | 34 | 235 等寬文字不裁切） -->
            <Complication type="LONG_TEXT">
                <ListConfiguration id="complication_size">
{chr(10).join(long_size_opts)}
                </ListConfiguration>
            </Complication>

            <Complication type="MONOCHROMATIC_IMAGE">
                <ListConfiguration id="complication_size">
{chr(10).join(mono_size_opts)}
                </ListConfiguration>
            </Complication>

            <Complication type="SMALL_IMAGE">
                <ListConfiguration id="complication_size">
{chr(10).join(small_size_opts)}
                </ListConfiguration>
            </Complication>
        </ComplicationSlot>"""


AMBIENT_ALPHA_RE = re.compile(r'(<Variant mode="AMBIENT" target="alpha" value=")\d+(" />)')


def hide_in_ambient(block: str) -> str:
    """將區塊內所有 AMBIENT alpha 變體設為 0，使其於 AOD 完全不顯示。"""
    return AMBIENT_ALPHA_RE.sub(r"\g<1>0\g<2>", block)


def build_watchface_xml(is_wff4: bool) -> str:
    top_slot = render_capsule_slot(
        slot_id=1,
        display_name="slot_top_name",
        x=120,
        y=92,
        w=210,
        h=38,
        default_provider="DAY_AND_DATE",
        default_type="SHORT_TEXT",
        is_wff4=is_wff4,
    )
    bottom_slot = render_capsule_slot(
        slot_id=2,
        display_name="slot_bottom_name",
        x=130,
        y=320,
        w=190,
        h=38,
        default_provider="WATCH_BATTERY",
        default_type="RANGED_VALUE",
        is_wff4=is_wff4,
    )
    arc_blocks = "\n\n".join(render_arc_slot(slot, is_wff4) for slot in ARC_SLOTS)
    if AOD_TIME_ONLY:
        top_slot = hide_in_ambient(top_slot)
        bottom_slot = hide_in_ambient(bottom_slot)
        arc_blocks = hide_in_ambient(arc_blocks)

    return f"""<?xml version="1.0" encoding="utf-8"?>
<WatchFace width="450" height="450" clipShape="CIRCLE">
    <Metadata key="CLOCK_TYPE" value="DIGITAL" />
    <Metadata key="PREVIEW_TIME" value="10:08:32" />

{render_user_configurations(is_wff4)}

{render_bitmap_fonts()}

    <Scene backgroundColor="#FF000000">
{render_background_layer(is_wff4)}

{render_clock_styles()}

{top_slot}

{bottom_slot}

{arc_blocks}
    </Scene>
</WatchFace>
"""


def validate_xml(xml_text: str, label: str, strings_path: str, drawable_dir: str) -> None:
    root = ET.fromstring(xml_text)
    assert root.tag == "WatchFace", f"{label}: root must be WatchFace"

    # Load valid string names and drawable names
    strings_root = ET.parse(strings_path).getroot()
    valid_strings = {el.attrib["name"] for el in strings_root.findall("string")}
    valid_drawables = {os.path.splitext(f)[0] for f in os.listdir(drawable_dir)}

    # Check all displayName references
    for el in root.iter():
        dn = el.attrib.get("displayName")
        if dn:
            assert dn in valid_strings, f"{label}: missing string resource '{dn}'"
        icon = el.attrib.get("icon")
        if icon:
            assert icon in valid_drawables, f"{label}: missing drawable icon '{icon}'"
        res = el.attrib.get("resource")
        if res and not res.startswith("["):
            assert res in valid_drawables, f"{label}: missing drawable resource '{res}'"
        default_img = el.attrib.get("defaultImageResource")
        if default_img:
            assert default_img in valid_drawables, f"{label}: missing defaultImageResource '{default_img}'"

    # Ensure no nested ListConfiguration inside ListConfiguration
    def check_no_nested_list(node: ET.Element, inside_list: bool = False) -> None:
        is_list = node.tag == "ListConfiguration"
        if is_list and inside_list:
            raise AssertionError(f"{label}: nested ListConfiguration found (id={node.attrib.get('id')})")
        for child in node:
            check_no_nested_list(child, inside_list or is_list)

    scene = root.find("Scene")
    assert scene is not None
    check_no_nested_list(scene)

    if AOD_TIME_ONLY:
        for slot in scene.iter("ComplicationSlot"):
            for v in slot.iter("Variant"):
                if v.attrib.get("mode") == "AMBIENT" and v.attrib.get("target") == "alpha":
                    assert v.attrib.get("value") == "0", (
                        f"{label}: complication slot {slot.attrib.get('slotId')} still visible in AOD"
                    )
    print(f"[OK] {label}: XML well-formed, all string/drawable refs valid, no nested ListConfiguration")


def main() -> None:
    targets = [
        ("wear-watchface/src/wff1/res/raw/watchface.xml", False, "wff1"),
        ("wear-watchface/src/wff4/res/raw/watchface.xml", True, "wff4"),
    ]
    strings_path = "wear-watchface/src/main/res/values/strings.xml"
    drawable_dir = "wear-watchface/src/main/res/drawable-nodpi"

    for out_path, is_wff4, label in targets:
        xml_text = build_watchface_xml(is_wff4)
        validate_xml(xml_text, label, strings_path, drawable_dir)
        os.makedirs(os.path.dirname(out_path), exist_ok=True)
        with open(out_path, "w", encoding="utf-8") as f:
            f.write(xml_text)
        print(f"Wrote {out_path} ({len(xml_text)} bytes)")


if __name__ == "__main__":
    main()
