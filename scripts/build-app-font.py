#!/usr/bin/env python3
"""Builds the app's text font: Rubik letters with JetBrains Mono digits.

Android cannot limit a font to some characters the way the website does with
unicode-range, so the two are merged into one file per weight. Only 0-9 come from
JetBrains Mono; separators such as : . / - stay in the text font, as on the website.

Both sources are under the SIL Open Font License, which allows a merged font under
another name. Their licences ship in app/src/main/assets/font-licenses.

Usage: pip install fonttools
       build-app-font.py Rubik.ttf JetBrainsMono.ttf
Sources: github.com/google/fonts, ofl/rubik and ofl/jetbrainsmono.
"""
import sys
from io import BytesIO
from pathlib import Path

from fontTools.pens.recordingPen import DecomposingRecordingPen
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.subset import Options, Subsetter
from fontTools.ttLib import TTFont
from fontTools.ttLib.scaleUpem import scale_upem
from fontTools.varLib.instancer import instantiateVariableFont

FAMILY = "Yahpaz Sans"
FONT_FOLDER = Path(__file__).parent.parent / "app/src/main/res/font"
WEIGHTS = {"regular": 400, "medium": 500, "semibold": 600, "bold": 700}
DIGITS = "0123456789"
KEPT_RANGES = [
    (0x0020, 0x024F),  # Latin
    (0x0300, 0x036F),  # combining marks
    (0x0590, 0x05FF),  # Hebrew
    (0x2000, 0x206F),  # punctuation and direction marks
    (0x20A0, 0x20BF),  # currency
    (0x2100, 0x22FF),  # letterlike symbols, arrows, maths
    (0xFB1D, 0xFB4F),  # Hebrew presentation forms
]
WINDOWS_NAMES = (3, 1, 0x409)


def main(letters_path: str, digits_path: str) -> None:
    letters_source = BytesIO()
    letters_without_digits(letters_path).save(letters_source)
    for style, weight in WEIGHTS.items():
        letters = at_weight(TTFont(letters_source), weight)
        digits = at_weight(TTFont(digits_path), weight)
        add_digits(letters, digits)
        rename(letters, style)
        letters.save(FONT_FOLDER / f"yahpaz_sans_{style}.ttf")


def at_weight(font: TTFont, weight: int) -> TTFont:
    """Fixes the weight and leaves any other design axis at its default."""
    location = {axis.axisTag: axis.defaultValue for axis in font["fvar"].axes}
    return instantiateVariableFont(font, location | {"wght": weight})


def letters_without_digits(path: str) -> TTFont:
    font = TTFont(path)
    options = Options()
    options.layout_features = ["kern", "mark", "mkmk", "ccmp", "locl"]
    options.hinting = False
    kept = {code for first, last in KEPT_RANGES for code in range(first, last + 1)}
    subsetter = Subsetter(options)
    subsetter.populate(unicodes=kept - {ord(digit) for digit in DIGITS})
    subsetter.subset(font)
    return font


def add_digits(letters: TTFont, digits: TTFont) -> None:
    scale_upem(digits, letters["head"].unitsPerEm)
    source_glyphs = digits.getGlyphSet()
    source_names = {digit: digits.getBestCmap()[ord(digit)] for digit in DIGITS}
    new_names = {digit: f"digit{digit}.jetbrains" for digit in DIGITS}
    letters.setGlyphOrder(letters.getGlyphOrder() + list(new_names.values()))
    for digit in DIGITS:
        recording = DecomposingRecordingPen(source_glyphs)
        source_glyphs[source_names[digit]].draw(recording)
        pen = TTGlyphPen(None)
        recording.replay(pen)
        letters["glyf"][new_names[digit]] = pen.glyph()
        letters["hmtx"][new_names[digit]] = digits["hmtx"][source_names[digit]]
        for table in letters["cmap"].tables:
            if table.isUnicode():
                table.cmap[ord(digit)] = new_names[digit]


def rename(font: TTFont, style: str) -> None:
    title = style.capitalize()
    names = font["name"]
    copyright_notice = (
        f"{names.getDebugName(0)}. Digits: Copyright 2020 The JetBrains Mono Project Authors "
        "(https://github.com/JetBrains/JetBrainsMono)"
    )
    values = {
        0: copyright_notice,
        1: f"{FAMILY} {title}",
        2: "Regular",
        3: f"{FAMILY} {title}",
        4: f"{FAMILY} {title}",
        6: f"{FAMILY.replace(' ', '')}-{title}",
    }
    for name_id, value in values.items():
        names.removeNames(nameID=name_id)
        names.setName(value, name_id, *WINDOWS_NAMES)


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
