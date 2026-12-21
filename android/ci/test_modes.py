"""Exercise the new-game sheet and curated puzzles from the Chinese home page."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET


def verify_grid(side, suffix):
    # Reuse the last successful UI dump. Count the actual controls, so a
    # stale 9x9 board cannot pass a smaller-board test by matching one cell.
    nodes = ET.parse(Path('build/screens/last.xml')).iter('node')
    labels = [node.get('content-desc', '') for node in nodes]
    cells = [s for s in labels if re.match(r'第\d行第\d列，', s)]
    keys = [s[0] for s in labels if re.fullmatch(r'\d，还剩\d个', s)]
    assert len(cells) == side * side, (side, len(cells))
    assert sorted(keys) == list('123456789'[:side]), keys
    if suffix:
        assert any(re.search(suffix, cell) for cell in cells), (suffix, cells[:2])


def modes(tap, wait, snap, shell):
    options = [
        ('4×4', 4, '', '12-grid-4'),
        ('6×6', 6, '', '13-grid-6'),
        ('对角线', 9, '，对角线', '14-diagonal'),
        ('锯齿', 9, r'，宫 \d', '15-jigsaw'),
        ('杀手', 9, r'，笼 \d+，和 \d+', '16-killer'),
    ]
    for name, side, suffix, filename in options:
        tap('棋盘, .*')
        tap(name)
        tap('开始新游戏')
        wait(fr'第{side}行第{side}列，.*')
        verify_grid(side, suffix)
        snap(filename)
        shell('input', 'keyevent', 'BACK')

    tap('题库')
    snap('17-library')
    tap('第 1 题, 未开始')
    cell = tap(r'第\d行第\d列，空格')
    verify_grid(9, '')
    tap(r'1，还剩\d个')
    tap('返回')
    tap('题库')
    tap(r'第 1 题, \d+%')
    wait(cell.removesuffix('空格') + r'1(，错误)?')
    tap('检查点')
    tap('开局')
    tap('从这里试走')
    wait(cell)
    snap('17-practice')
    tap('返回')
    tap('题库')
    tap(r'第 1 题, \d+%')
    wait(cell.removesuffix('空格') + r'1(，错误)?')
    tap('返回')
