"""Exercise the installed debug build on a clean Android 15 AVD."""
from pathlib import Path
import re
import struct
import subprocess
import time
import xml.etree.ElementTree as ET
from test_modes import modes

APP = 'io.oranix.sudoku.debug'
OUT = Path('build/screens')
DUMP = '/sdcard/sudoku.xml'


def adb(*args):
    return subprocess.check_output(['adb', *map(str, args)], timeout=35)


def shell(*args):
    return adb('shell', *args)


def start():
    shell('am', 'start', '-W', '-n', APP + '/io.oranix.sudoku.MainActivity')


def snap(name):
    time.sleep(.4)
    png = adb('exec-out', 'screencap', '-p')
    (OUT / (name + '.png')).write_bytes(png)
    return struct.unpack('>II', png[16:24])


def rotate(position):
    # Rotate with our window in front. The emulator launcher can force its own
    # orientation and overwrite a lock applied between force-stop and launch.
    for _ in range(3):
        shell('wm', 'user-rotation', 'lock', position)
        shell('settings', 'put', 'system', 'user_rotation', position)
        time.sleep(1.5)
        png = adb('exec-out', 'screencap', '-p')
        w, h = struct.unpack('>II', png[16:24])
        print('Rotation', position, w, h, flush=True)
        if (w > h) == (position == 1):
            return
    raise AssertionError('Could not rotate emulator')


def wait(pattern):
    labels = []
    for _ in range(4):
        time.sleep(.45)
        reply = shell('uiautomator', 'dump', DUMP)
        if b'dumped' not in reply:
            print(reply, flush=True)
            continue
        xml = adb('exec-out', 'cat', DUMP)
        (OUT / 'last.xml').write_bytes(xml)
        labels = []
        for n in ET.fromstring(xml).iter('node'):
            label = n.get('content-desc') or n.get('text')
            if not label:
                continue
            labels.append(label)
            if re.fullmatch(pattern, label, re.I):
                x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
                print('Found', label, n.get('bounds'), flush=True)
                return (x1 + x2) // 2, (y1 + y2) // 2, label
    raise AssertionError((pattern, labels[:16]))


def tap(pattern):
    x, y, label = wait(pattern)
    shell('input', 'tap', x, y)
    return label


def exercise():
    start()
    wait('Start new puzzle')
    snap('01-home')
    tap('Start new puzzle')
    wait('Got it')
    snap('02-guide')
    tap('Got it')
    cell = tap(r'Row \d, column \d, blank')
    x, y, _ = wait(r'3, \d remaining')
    shell('input', 'swipe', x, y, x, y - 85, 220)
    note = cell + ', candidates 3'
    wait(note)
    width, height = snap('03-portrait')
    assert width < height
    rotate(1)
    wait(note)
    width, height = snap('04-landscape')
    assert width > height
    shell('am', 'force-stop', APP)
    start()
    rotate(0)
    tap('Continue this puzzle')
    wait(note)
    tap(r'5, \d remaining')
    wait(cell.removesuffix('blank') + '5(, incorrect)?')
    tap('Undo')
    wait(note)
    tap(r'4, \d remaining')
    wait(cell.removesuffix('blank') + '4(, incorrect)?')
    tap('Checkpoints')
    wait('Current')
    wait('Step 2')
    snap('05-checkpoints')
    shell('input', 'keyevent', 'BACK')
    tap('Undo')
    wait(note)
    tap('Back')
    tap('History')
    snap('06-history')
    tap('Stats')
    snap('07-stats')
    tap('Settings')
    snap('08-settings')
    tap('Preferences, .*')
    tap('.*English')
    tap('Dark paper')
    tap('Done')
    tap('首页')
    wait('继续这一局')
    width, height = snap('09-home-zh')
    assert width < height
    tap('继续这一局')
    wait('第.*候选 3')
    width, height = snap('10-portrait-zh')
    assert width < height
    rotate(1)
    wait('第.*候选 3')
    width, height = snap('11-landscape-zh')
    assert width > height
    rotate(0)
    tap('返回')
    modes(tap, wait, snap, shell)
    tap('导入题目')
    tap('经典题面')
    shell('input', 'text', '4010104301043400')
    tap('开始')
    x1, y1, _ = wait('第4行第3列，空格')
    x2, y2, _ = wait('第4行第4列，空格')
    shell('input', 'draganddrop', x1, y1, x2, y2, 650)
    wait('已选 2 格，退出多选')
    tap('3，还剩.*')
    wait('第4行第3列，空格，候选 3')
    wait('第4行第4列，空格，候选 3')
    snap('18-multi-select')
    tap('已选 2 格，退出多选')
    tap('撤销')
    wait('第4行第3列，空格')
    wait('第4行第4列，空格')
    tap('提示')
    wait('第 .* 行，第 .* 列')
    snap('18-hint')


def watch():
    # Run the real watch activity in a square window on the phone AVD.
    shell('am', 'force-stop', APP)
    try:
        shell('wm', 'size', '480x480')
        shell('wm', 'density', '360')
        shell('am', 'start', '-W', '-n', APP + '/io.oranix.sudoku.MainActivity',
              '--ez', 'previewWatch', 'true')
        # Android shows its own first-time immersive-mode explanation on a clean AVD.
        x, y, label = wait('Got it|New puzzle')
        if label.lower() == 'got it':
            shell('input', 'tap', x, y)
            wait('New puzzle')
        snap('19-watch-home')
        tap('New puzzle')
        wait('Box 1')
        snap('20-watch-board')
        tap('Box 1')
        cell = tap(r'Row [1-3], column [1-3], blank')
        tap('Digit 3')
        wait(cell.removesuffix('blank') + '3')
        snap('21-watch-box')
    finally:
        shell('wm', 'size', 'reset')
        shell('wm', 'density', 'reset')


try:
    exercise()
    watch()
except Exception:
    snap('failure')
    raise
