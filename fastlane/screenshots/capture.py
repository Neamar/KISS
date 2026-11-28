#!/usr/bin/env python3
"""
Captures raw Play Store screenshots of KISS from a running emulator.

Usage: capture.py [setup] [shot ...]
  setup      seed contacts, demo status bar, KISS as home (once per fresh emulator)
  shot ids   e.g. "1 3"; default: every shot

Expects a rooted (google_apis) 1080x2400 emulator with KISS, WhatsApp and Signal installed,
see README.md. Raw captures go to ../graphic_templates/raw/<id>.png, then run generate_graphics.py.
"""
import os
import re
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET

SERIAL = os.environ.get('ANDROID_SERIAL', 'emulator-5600')
ADB = os.path.expanduser('~/Android/Sdk/platform-tools/adb')
HERE = os.path.dirname(os.path.abspath(__file__))
RAW = os.path.join(HERE, '..', 'graphic_templates', 'raw')
# Licensed wallpapers (Freepik), not redistributable: in the git-ignored design/ folder at the repository root
WALLPAPERS = os.path.expanduser(os.environ.get('KISS_WALLPAPERS', os.path.join(HERE, '..', '..', 'design')))
KISS = 'fr.neamar.kiss'
PREFS = '/data/data/%s/shared_prefs/%s_preferences.xml' % (KISS, KISS)
AVATARS = os.path.join(WALLPAPERS, 'avatars')
WIDTH, HEIGHT = 1080, 2400

WA = 'com.whatsapp'
SIGNAL = 'org.thoughtcrime.securesms'
ARCTICONS = 'com.donnnno.arcticons'
WA_MSG = 'vnd.android.cursor.item/vnd.com.whatsapp.profile'
WA_CALL = 'vnd.android.cursor.item/vnd.com.whatsapp.voip.call'
SIGNAL_MSG = 'vnd.android.cursor.item/vnd.org.thoughtcrime.securesms.contact'
SIGNAL_CALL = 'vnd.android.cursor.item/vnd.org.thoughtcrime.securesms.call'

# Fictional 555-01xx numbers. Apps add a WhatsApp / Signal raw contact joined to the same person.
CONTACTS = [
    ('Catherine Hughes', '+12025550101', []),
    ('Sam Carter', '+12025550102', []),
    ('Samantha Reed', '+12025550103', [WA]),
    ('Samuel Brooks', '+12025550104', [SIGNAL]),
    ('Oliver Bennett', '+12025550105', [WA]),
    ('Emily Clarke', '+12025550106', []),
    ('James Walker', '+12025550107', [SIGNAL]),
    ('Grace Thompson', '+12025550108', []),
]

FAVORITES = [
    'app://com.google.android.dialer/com.google.android.dialer.extensions.GoogleDialtactsActivity',
    'app://com.google.android.apps.messaging/com.google.android.apps.messaging.ui.ConversationListActivity',
    'app://com.android.chrome/com.google.android.apps.chrome.Main',
    'app://com.google.android.apps.photos/com.google.android.apps.photos.home.HomeActivity',
    'app://com.android.camera2/com.android.camera.CameraLauncher',
]


def adb(*args, check=True):
    return subprocess.run([ADB, '-s', SERIAL] + list(args), check=check, capture_output=True, text=True).stdout


def sh(cmd, check=True):
    return adb('shell', cmd, check=check)


# ---------- contacts ----------

def content_insert(uri, **binds):
    parts = ['content', 'insert', '--uri', uri]
    for k, v in binds.items():
        t = 'i' if isinstance(v, int) else 's'
        parts += ['--bind', "%s:%s:'%s'" % (k, t, str(v).replace("'", ""))]
    sh(' '.join(parts))


def query(uri, projection, where):
    return sh('content query --uri %s --projection %s --where "%s"' % (uri, projection, where))


def raw_contact_id(source_id):
    m = re.search(r'_id=(\d+)', query('content://com.android.contacts/raw_contacts', '_id', "sourceid='%s'" % source_id))
    assert m, 'raw contact %s not created' % source_id
    return int(m.group(1))


def add_raw_contact(source_id, name, account_type=None):
    binds = {'sourceid': source_id}
    if account_type:
        binds.update(account_type=account_type, account_name=account_type)
    content_insert('content://com.android.contacts/raw_contacts', **binds)
    rid = raw_contact_id(source_id)
    content_insert('content://com.android.contacts/data', raw_contact_id=rid,
                   mimetype='vnd.android.cursor.item/name', data1=name)
    return rid


def add_data(rid, mimetype, **data):
    content_insert('content://com.android.contacts/data', raw_contact_id=rid, mimetype=mimetype, **data)


CONTACTS_DB = '/data/data/com.android.providers.contacts/databases/contacts2.db'


def set_photos(rids):
    """Uses AVATARS/<name>.jpg as contact photos, when present.
    The shell can't write photo blobs through the provider, so they go straight into its database."""
    sql = []
    for name, rid in rids.items():
        src = os.path.join(AVATARS, name + '.jpg')
        if not os.path.exists(src):
            print('no avatar for', name)
            continue
        jpg = subprocess.run(['magick', src, '-resize', '256x256^', '-gravity', 'center', '-extent', '256x256',
                              '-quality', '90', 'jpg:-'], check=True, capture_output=True).stdout
        sql.append("INSERT INTO data (raw_contact_id, mimetype_id, data15) SELECT %d, _id, X'%s' FROM mimetypes "
                   "WHERE mimetype = 'vnd.android.cursor.item/photo';" % (rid, jpg.hex()))
        sql.append("UPDATE contacts SET photo_id = last_insert_rowid() "
                   "WHERE _id = (SELECT contact_id FROM raw_contacts WHERE _id = %d);" % rid)
    if not sql:
        return
    with tempfile.NamedTemporaryFile('w', suffix='.sql', delete=False) as f:
        f.write('\n'.join(sql))
    adb('push', f.name, '/data/local/tmp/photos.sql')
    os.unlink(f.name)
    sh('am force-stop com.android.providers.contacts; sqlite3 %s < /data/local/tmp/photos.sql' % CONTACTS_DB)


def seed_contacts():
    sh('pm clear com.android.providers.contacts')
    rids = {}
    for i, (name, phone, apps) in enumerate(CONTACTS):
        rid = add_raw_contact('kiss-%d' % i, name)
        add_data(rid, 'vnd.android.cursor.item/phone_v2', data1=phone, data2=2)
        rids[name] = rid
        for app in apps:
            arid = add_raw_contact('kiss-%d-%s' % (i, app), name, app)
            if app == WA:
                jid = phone[1:] + '@s.whatsapp.net'
                add_data(arid, WA_MSG, data1=jid, data2='WhatsApp', data3='Message ' + phone)
                add_data(arid, WA_CALL, data1=jid, data2='WhatsApp', data3='Voice call ' + phone)
            else:
                add_data(arid, SIGNAL_MSG, data1=phone, data2='Signal', data3='Message ' + phone)
                add_data(arid, SIGNAL_CALL, data1=phone, data2='Signal', data3='Free call ' + phone)
            # type 1 = TYPE_KEEP_TOGETHER: one person with phone and messenger rows
            content_insert('content://com.android.contacts/aggregation_exceptions', type=1, raw_contact_id1=rid, raw_contact_id2=arid)
    set_photos(rids)


def lookup_key(name):
    m = re.search(r'lookup=(\S+)', query('content://com.android.contacts/contacts', 'lookup', "display_name='%s'" % name))
    return m.group(1)


# ---------- screen ----------

def ui_bounds(text):
    """Center of the first on-screen node whose text or content-desc is text, None if absent."""
    sh('uiautomator dump /sdcard/ui.xml', check=False)
    xml = sh('cat /sdcard/ui.xml')
    for node in re.findall(r'<node [^>]*>', xml):
        if 'text="%s"' % text in node or 'content-desc="%s"' % text in node:
            x1, y1, x2, y2 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups())
            return (x1 + x2) // 2, (y1 + y2) // 2
    return None


def tap_text(text, timeout=15, scroll=False):
    end = time.time() + timeout
    while time.time() < end:
        pos = ui_bounds(text)
        if pos:
            sh('input tap %d %d' % pos)
            return
        if scroll:
            sh('input swipe 540 1900 540 900 500')
        time.sleep(1)
    raise RuntimeError('"%s" never appeared on screen' % text)


def gboard_hide_suggestion_strip():
    """Gboard 15 ignores KISS's TYPE_TEXT_FLAG_NO_SUGGESTIONS and keeps a strip above the keys, unless disabled."""
    sh('am start -W -n com.google.android.inputmethod.latin/com.google.android.apps.inputmethod.latin.preference.SettingsActivity')
    tap_text('Text correction')
    time.sleep(1)
    sh('uiautomator dump /sdcard/ui.xml')
    first_switch = re.search(r'<node [^>]*checkable="true" checked="(true|false)"', sh('cat /sdcard/ui.xml'))
    if first_switch and first_switch.group(1) == 'true':
        tap_text('Show suggestion strip')
    sh('input keyevent HOME')


def demo_mode():
    sh('settings put global sysui_demo_allowed 1')
    for extras in ['enter', 'clock -e hhmm 1000', 'battery -e level 100 -e plugged false',
                   'network -e wifi show -e level 4 -e fully true -e mobile hide',
                   'notifications -e visible false']:
        cmd, _, rest = extras.partition(' ')
        sh('am broadcast -a com.android.systemui.demo -e command %s %s' % (cmd, rest))


WALLPAPER_PICKER = 'com.google.android.apps.wallpaper'
current_wallpaper = None


def set_wallpaper(name, dim=0.0):
    """Crops WALLPAPERS/<name> to the screen and sets it on home and lock screens, through the system picker.
    dim (0-1) darkens it, the way Android's wallpaper dimming does, to keep results readable on bright areas."""
    global current_wallpaper
    sh('cmd wallpaper set-dim-amount %s' % dim)
    if current_wallpaper == name:
        return
    target = 'kiss-' + os.path.splitext(name)[0] + '.jpg'
    with tempfile.TemporaryDirectory() as tmp:
        cropped = os.path.join(tmp, target)
        subprocess.run(['magick', os.path.join(WALLPAPERS, name), '-resize', '%dx%d^' % (WIDTH, HEIGHT),
                        '-gravity', 'center', '-extent', '%dx%d' % (WIDTH, HEIGHT), '-quality', '92', cropped], check=True)
        adb('push', cropped, '/sdcard/Pictures/' + target)
    sh('am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/' + target)
    time.sleep(2)
    media_id = re.findall(r'_id=(\d+)', query('content://media/external/images/media', '_id', "_display_name='%s'" % target))[-1]
    sh('pm grant %s android.permission.READ_MEDIA_IMAGES' % WALLPAPER_PICKER, check=False)
    sh('am start -W -a android.intent.action.ATTACH_DATA -n %s/com.android.wallpaper.picker.StandalonePreviewActivity '
       '-d content://media/external/images/media/%s -t image/jpeg --grant-read-uri-permission' % (WALLPAPER_PICKER, media_id))
    tap_text('Set wallpaper')
    tap_text('Set')  # dialog with lock + home screen both ticked by default
    time.sleep(3)
    current_wallpaper = name


# ---------- KISS preferences ----------

BASE_PREFS = {
    'favorite-apps-list': ';' + ';'.join(FAVORITES) + ';',
    'first-run-favorites': False,
    'display-keyboard': False,
    'theme': 'transparent',
    'night-mode': 'follow-system',
    'primary-color': '#4caf50',
    'themed-icons': False,
    'icons-pack': 'default',
    'force-adaptive': True,
    'widgets-conf': '',
    'tags-visible': False,
    'history-hide': False,
    'favorites-hide': False,
    'enable-favorites-bar': True,  # every key a shot overrides must be reset here
    'enable-app-history': False,  # empty history: home shows the intro screen, not our test launches
    'contact-action-left': 'sms',
    'contact-action-right': 'call',
    'contact-action-left-overrides': set(),
    'contact-action-right-overrides': set(),
    'excluded-apps': {KISS + '/' + KISS + '.MainActivity'},  # KISS's own default
}
SYSTEM_COLOR = '#00FFFFFF'  # UIColors.COLOR_SYSTEM: Material You colors, from the wallpaper


def write_prefs(overrides):
    """Rewrites KISS shared preferences: current values (KISS defaults after first run) + BASE_PREFS + overrides."""
    sh('am force-stop ' + KISS)
    current = sh('cat ' + PREFS, check=False)
    root = ET.fromstring(current) if '<map' in current else ET.Element('map')
    for key, value in {**BASE_PREFS, **overrides}.items():
        for old in root.findall("*[@name='%s']" % key):
            root.remove(old)
        if isinstance(value, bool):
            ET.SubElement(root, 'boolean', name=key, value=str(value).lower())
        elif isinstance(value, set):
            node = ET.SubElement(root, 'set', name=key)
            for v in sorted(value):
                ET.SubElement(node, 'string').text = v
        else:
            ET.SubElement(root, 'string', name=key).text = value
    xml = "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n" + ET.tostring(root, encoding='unicode')
    with tempfile.NamedTemporaryFile('w', suffix='.xml', delete=False) as f:
        f.write(xml)
    adb('push', f.name, '/data/local/tmp/kiss_prefs.xml')
    os.unlink(f.name)
    owner = sh('stat -c %U:%G /data/data/' + KISS).strip()
    # As the home app, KISS restarts right after the first force-stop, with the old preferences in memory: stop it again
    sh('cp /data/local/tmp/kiss_prefs.xml %s && chown %s %s && chmod 660 %s && restorecon %s && am force-stop %s'
       % (PREFS, owner, PREFS, PREFS, PREFS, KISS))


def start_kiss(prefs=None):
    write_prefs(prefs or {})
    sh('am start -W -a android.intent.action.MAIN -c android.intent.category.HOME -n %s/.MainActivity' % KISS)
    time.sleep(3)


def search(text):
    tap_text('Search apps, contacts, …')
    time.sleep(1)
    sh("input text '%s'" % text)
    time.sleep(2)


def add_clock_widget():
    """Adds Arcticons' digital clock widget to KISS (minimalistic mode only) through KISS's own menu."""
    tap_text('Menu')
    tap_text('Add widget')
    tap_text('Digital Clock Widget', timeout=30, scroll=True)
    time.sleep(2)
    if ui_bounds('Create'):  # bind permission dialog, until "always allow" is ticked
        tap_text('Create')
    time.sleep(2)


def capture(shot_id):
    os.makedirs(RAW, exist_ok=True)
    demo_mode()  # the wallpaper picker and settings screens can reset it
    sh('date %s.00' % time.strftime('%m%d1000%Y'))  # widgets show the real clock, match the demo status bar
    time.sleep(1)
    with open(os.path.join(RAW, '%s.png' % shot_id), 'wb') as f:
        f.write(subprocess.run([ADB, '-s', SERIAL, 'exec-out', 'screencap', '-p'], check=True, capture_output=True).stdout)
    print('captured', shot_id)


# ---------- shots ----------

MOUNTAIN_DIM = 0.35  # its bright horizon sits right behind the second row of results

def shot_1():
    """Type a few letters. Launch anything."""
    set_wallpaper('nature-phone-wallpaper-background-blue-hour-from-car-window.jpg', dim=MOUNTAIN_DIM)
    start_kiss()
    search('ca')


def shot_2():
    """A calm home screen."""
    set_wallpaper('beautiful-photo-sea-waves.jpg')
    start_kiss({'history-hide': True, 'primary-color': SYSTEM_COLOR})
    add_clock_widget()


def shot_3():
    """Call or text without opening an app: one messenger button, next to the regular call button."""
    set_wallpaper('abstract-art-background-phone-wallpaper.jpg')
    start_kiss({'contact-action-left-overrides': {WA_MSG + ' ' + lookup_key('Samantha Reed'), SIGNAL_MSG + ' ' + lookup_key('Samuel Brooks')}})
    search('sam')


def shot_4():
    """Make it yours."""
    set_wallpaper('wet-monstera-deliciosa-plant-leaves-garden.jpg')
    start_kiss({'icons-pack': ARCTICONS, 'force-adaptive': False, 'primary-color': '#7b1fa2',
                'excluded-apps': BASE_PREFS['excluded-apps'] | {ARCTICONS + '/' + ARCTICONS + '.activities.MainActivity'}})
    tap_text('Display app list')
    time.sleep(2)


def shot_5():
    """Widgets, gestures, tags & 100+ settings."""
    start_kiss()
    sh('am start -W -n %s/.SettingsActivity' % KISS)
    time.sleep(2)


def shot_6():
    """Also a calculator and a web search."""
    set_wallpaper('nature-phone-wallpaper-background-blue-hour-from-car-window.jpg', dim=MOUNTAIN_DIM)
    start_kiss()
    search('12*7+3')


def shot_7():
    """Private by design: KISS's first-launch screen (empty history), whose middle row is about privacy."""
    set_wallpaper('nature-phone-wallpaper-background-blue-hour-from-car-window.jpg', dim=MOUNTAIN_DIM)
    start_kiss()


SHOTS = {str(i): f for i, f in enumerate([shot_1, shot_2, shot_3, shot_4, shot_5, shot_6, shot_7], 1)}


def setup():
    seed_contacts()
    sh('cmd package set-home-activity %s/.MainActivity' % KISS)
    sh('settings put system screen_off_timeout 1800000')
    sh('settings put global auto_time 0')  # capture() sets the clock to 10:00
    sh('settings put secure stylus_handwriting_enabled 0')  # emulator mouse clicks count as a stylus: Gboard then shows a handwriting sheet
    gboard_hide_suggestion_strip()
    sh('am force-stop ' + KISS)  # reload contacts


if __name__ == '__main__':
    args = sys.argv[1:]
    if 'setup' in args:
        setup()
        args.remove('setup')
    sh('input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard')
    demo_mode()
    for shot_id in args or SHOTS:
        SHOTS[shot_id]()
        capture(shot_id)
        sh('input keyevent BACK')
