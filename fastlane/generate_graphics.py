"""
Renders localized store graphics with Inkscape:
- featureGraphic.png: graphic_templates/featureGraphic.svg with the locale's short description,
- phoneScreenshots/<id>.png: each raw capture graphic_templates/raw/<id>.png (see screenshots/capture.py)
  framed by graphic_templates/phoneScreenshot.svg, captioned with screenshot_<id>.txt.

Every t:<name> placeholder in a template is replaced by the locale's <name>.txt (en-US as fallback),
except t:screenshot.text (screenshot_<id>.txt) and t:screenshot.image (the raw capture).
A locale missing any screenshot_<id>.txt gets no screenshots: the store then shows en-US ones.
"""
import glob
import sys
import os
import re
import shutil
import subprocess
import tempfile
from PIL import ImageFont
from xml.sax.saxutils import escape

HERE = os.path.dirname(os.path.abspath(__file__))
LOCALES_PREFIX = os.path.join(HERE, 'metadata', 'android')
TEMPLATES = os.path.join(HERE, 'graphic_templates')
locales = sorted(os.listdir(LOCALES_PREFIX))
raw_screenshots = sorted(glob.glob(os.path.join(TEMPLATES, 'raw', '*.png')))


def read_text(locale, name):
    for loc in (locale, 'en-US'):
        path = os.path.join(LOCALES_PREFIX, loc, name + '.txt')
        if os.path.exists(path):
            with open(path) as f:
                return f.readline().strip()
    raise FileNotFoundError('%s.txt missing in %s and en-US' % (name, locale))


def caption_size(caption):
    """Largest font size (84px at most) keeping a caption on two lines of the 960px text box, with the font Inkscape renders it with."""
    font_file = subprocess.run(['fc-match', '-f', '%{file}', 'Noto Sans:bold'], check=True, capture_output=True, text=True).stdout
    for size in range(84, 40, -2):
        font = ImageFont.truetype(font_file, size)
        lines = ['']
        for word in caption.split():
            line = (lines[-1] + ' ' + word).strip()
            if font.getlength(line) <= 920:  # margin: Inkscape wraps slightly earlier
                lines[-1] = line
            else:
                lines.append(word)
        if len(lines) <= 2:
            return size
    return size


assert caption_size('Call or text without opening an app') == 84
assert caption_size('Calculatrice et recherche web incluses') < 84


def build_image(template_path, out_path, values, locale):
    with open(template_path) as f:
        svg = f.read()

    def replace(m):
        name = m.group(1)
        return escape(values[name] if name in values else read_text(locale, name))

    svg = re.sub(r'(?<![A-Za-z-])t:([A-Za-z0-9_.-]+)', replace, svg)
    with tempfile.TemporaryDirectory() as tmp:
        svg_path = os.path.join(tmp, 'out.svg')
        with open(svg_path, 'w') as f:
            f.write(svg)
        subprocess.run(['inkscape', '--export-type=png', '--export-filename=' + out_path, svg_path],
                       check=True, capture_output=True)
    print('Generated %s for %s' % (os.path.basename(out_path), locale))


for locale in [l for l in locales if l in (sys.argv[1:] or locales)]:
    images = os.path.join(LOCALES_PREFIX, locale, 'images')

    if locale != 'en-US':
        build_image(os.path.join(TEMPLATES, 'featureGraphic.svg'), os.path.join(images, 'featureGraphic.png'),
                    {'featureGraphic.subtitle': read_text(locale, 'short_description')}, locale)

    screenshots_dir = os.path.join(images, 'phoneScreenshots')
    shutil.rmtree(screenshots_dir, ignore_errors=True)
    ids = [os.path.basename(p)[:-4] for p in raw_screenshots]
    if not all(os.path.exists(os.path.join(LOCALES_PREFIX, locale, 'screenshot_%s.txt' % i)) for i in ids):
        continue
    os.makedirs(screenshots_dir)
    for screenshot_id, raw in zip(ids, raw_screenshots):
        caption = read_text(locale, 'screenshot_' + screenshot_id)
        build_image(os.path.join(TEMPLATES, 'phoneScreenshot.svg'), os.path.join(screenshots_dir, screenshot_id + '.png'),
                    {'screenshot.text': caption, 'screenshot.fontsize': str(caption_size(caption)), 'screenshot.image': raw}, locale)
