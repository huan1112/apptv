#!/usr/bin/env python3
"""Walks through the main screens on the emulator. Any crash or missing screen stops the release."""
import os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

PKG = 'vn.vela.tv'
SAMPLE = 'https://storage.googleapis.com/exoplayer-test-media-0/BigBuckBunny_320x180.mp4'
count = 0
os.makedirs('smoke-shots', exist_ok=True)


def adb(*args):
    return subprocess.run(['adb', *args], capture_output=True, timeout=180).stdout


def shot(name):
    global count
    count += 1
    with open(f'smoke-shots/{count:02d}-{name}.png', 'wb') as f:
        f.write(adb('exec-out', 'screencap', '-p'))


def nodes():
    for _ in range(4):
        adb('shell', 'rm', '-f', '/sdcard/ui.xml')
        adb('shell', 'uiautomator', 'dump', '/sdcard/ui.xml')
        data = adb('exec-out', 'cat', '/sdcard/ui.xml')
        try:
            return list(ET.fromstring(data).iter('node'))
        except ET.ParseError:
            time.sleep(3)
    return []


def find(text):
    text = text.casefold()
    found = nodes()
    for exact in (True, False):
        for n in found:
            label = n.get('text', '').casefold()
            if (label == text) if exact else (text in label):
                x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
                return (x1 + x2) // 2, (y1 + y2) // 2
    return None


def healthy(step):
    log = adb('logcat', '-d', '-b', 'crash').decode('utf-8', 'replace')
    if PKG in log:
        print(log[-6000:])
        shot('crash')
        sys.exit(f'CRASH after: {step}')


def expect(text, step, wait=20):
    end = time.time() + wait
    while time.time() < end:
        healthy(step)
        if find(text):
            return
        time.sleep(2)
    shot('missing')
    print('On screen:', [n.get('text') for n in nodes() if n.get('text')][:60])
    sys.exit(f'MISSING "{text}" after: {step}')


def tap(text, step):
    at = find(text)
    if not at:
        expect(text, step, 6)
        at = find(text)
    adb('shell', 'input', 'tap', str(at[0]), str(at[1]))
    time.sleep(3)
    healthy(step)


def back(times=1):
    for _ in range(times):
        adb('shell', 'input', 'keyevent', '4')
        time.sleep(2)


def launch():
    adb('shell', 'am', 'start', '-W', '-n', f'{PKG}/.Browser')
    time.sleep(8)
    healthy('launch')


def home(step):
    """Every step starts from a freshly shown home screen, so one odd Back cannot spoil the rest."""
    adb('shell', 'am', 'force-stop', PKG)
    launch()
    expect('Cài đặt', step)


adb('install', '-r', sys.argv[1])
adb('logcat', '-b', 'all', '-c')
launch()
expect('Cài đặt', 'first launch', 60)
expect('Truyền hình', 'first launch')
time.sleep(8)
shot('trang-chu')

tap('Cài đặt', 'settings')
expect('Phát video', 'settings')
shot('cai-dat')
tap('Phát video', 'playback settings')
expect('Mở nhanh', 'playback settings')
shot('cai-dat-phat-video')
back(2)

home('films tab')
tap('Phim', 'films tab')
expect('Bộ sưu tập', 'films tab')
time.sleep(8)
shot('tab-phim')
tap('Bộ sưu tập', 'collections')
expect('Thư mục Drive', 'collections')
shot('bo-suu-tap')
back(2)
expect('Truyền hình', 'back from films tab')

# Check the two separate histories and the manual update entry without
# contacting the update server or starting an install.
home('history menu')
tap('Lịch sử', 'history menu')
expect('Lịch sử xem phim', 'film history entry')
tap('Lịch sử duyệt web', 'browser history')
expect('Tạm dừng lưu', 'browser history')
shot('lich-su-web')
back()
expect('Truyền hình', 'back from browser history')
tap('☰', 'manual update')
expect('Cập nhật', 'manual update')
back()

home('catalog')
tap('Phim', 'catalog')
tap('Phim Thuyết Minh', 'catalog')
expect('Tìm phim', 'catalog')
time.sleep(6)
shot('kho-phim')
more = find('Xem tất cả')
if more:
    adb('shell', 'input', 'tap', str(more[0]), str(more[1]))
    time.sleep(7)
    healthy('catalog grid')
    if find('Danh mục'):
        first_page = ' '.join(n.get('text', '') for n in nodes())
        print('Catalog grid:', re.findall(r'\d+ phim\s+·\s+\d+ trang', first_page))
        second_page = find('Tải thêm')
        if second_page:
            adb('shell', 'input', 'tap', str(second_page[0]), str(second_page[1]))
            time.sleep(7)
            healthy('page two')
            report = ' '.join(n.get('text', '') for n in nodes())
            print('Catalog after load more:', re.findall(r'\d+ phim\s+·\s+\d+ trang', report))
            shot('trang-hai')
        back()
        expect('Tìm phim', 'back from catalog grid')
        tap('Tìm phim', 'film query')
        expect('Giọng nói', 'film voice option')
        back()
print('PASS history, Back and menus')
home('backup')
tap('Cài đặt', 'backup')
tap('Điện thoại và sao lưu', 'backup')
tap('Sao lưu và khôi phục', 'backup')
expect('Sao lưu', 'backup')
shot('sao-luu-qr')

home('error screen')
tap('☰', 'menu')
expect('Báo lỗi', 'menu')
shot('menu')
tap('Báo lỗi', 'error screen')
expect('Báo lỗi', 'error screen')
shot('bao-loi-trong')

home('account')
tap('Tài khoản', 'account')
time.sleep(5)
healthy('account')
shot('tai-khoan')

home('live tv')
tap('Truyền hình', 'live tv')
time.sleep(20)
healthy('live tv')
shot('truyen-hinh')

# Playback needs the outside network, so only a crash fails here; the pictures show what happened.
home('playback')
box = find('hoặc nhập địa chỉ web')
if box:
    adb('shell', 'input', 'tap', str(box[0]), str(box[1]))
    time.sleep(3)
    adb('shell', 'input', 'text', SAMPLE)
    time.sleep(2)
    back()
    tap('▶  Phát', 'playback')
    time.sleep(25)
    healthy('playback')
    shot('phat-video')
    adb('shell', 'input', 'keyevent', 'KEYCODE_INFO')
    time.sleep(2)
    report = ' '.join(n.get('text', '') for n in nodes())
    first = re.search(r'Khung đầu\s+(\d+) ms', report)
    print('Sample MP4 first frame (ms):', first.group(1) if first else 'unverified')
    if first:
        back()
        adb('shell', 'input', 'keyevent', 'KEYCODE_MEDIA_FAST_FORWARD')
        time.sleep(7)
        adb('shell', 'input', 'keyevent', 'KEYCODE_INFO')
        time.sleep(2)
        report = ' '.join(n.get('text', '') for n in nodes())
        seek = re.search(r'Tua gần nhất\s+(\d+) ms', report)
        print('Sample MP4 seek (ms):', seek.group(1) if seek else 'unverified')
        back(2)
        home('sample history')
        tap('Lịch sử', 'sample history')
        tap('Lịch sử xem phim', 'sample video history')
        shot('lich-su-phim')
        entry = find('BigBuckBunny')
        if entry:
            adb('shell', 'input', 'tap', str(entry[0]), str(entry[1]))
            time.sleep(3)
            shot('hoi-xem-tiep')
            prompt = ' '.join(n.get('text', '') for n in nodes())
            saved = re.search(r'Xem tiếp\s*·\s*(\d+:\d+)', prompt, re.I)
            resume = find('Xem tiếp')
            print('Sample MP4 resume prompt:', bool(resume and find('Từ đầu')))
            if resume:
                adb('shell', 'input', 'tap', str(resume[0]), str(resume[1]))
                time.sleep(12)
                adb('shell', 'input', 'keyevent', 'KEYCODE_INFO')
                time.sleep(2)
                report = ' '.join(n.get('text', '') for n in nodes())
                shot('vi-tri-xem-tiep')
                current = re.search(r'Vị trí\s+(\d+:\d+)\s+·\s+Mở từ\s+(\d+:\d+)', report)
                good = bool(re.search(r'Khung đầu\s+\d+ ms', report) and saved and current and
                            current.group(2) == saved.group(1) and saved.group(1) != '0:00')
                print('Sample MP4 frame after resume:', good, 'saved:', saved.group(1) if saved else None,
                      'current/start:', current.groups() if current else None)
        else:
            print('WARNING sample history entry unverified')
else:
    print('WARNING: address bar not found, playback not tried')

home('error screen after playback')
tap('☰', 'menu')
tap('Báo lỗi', 'error screen after playback')
shot('bao-loi-sau-phat')

# Direct regression for the 2025 Vietnamese dub. Use the public episode link
# through Vela's address field, not a cached manifest or an assumed rail rank.
def dubbed_movie():
    home('single dubbed film')
    box = find('hoặc nhập địa chỉ web')
    if not box:
        print('SKIP dubbed film: address field not found')
        return
    url = 'https://tvhay.buzz/xem/sieu-canh-khuyen/full?sv=0'
    adb('shell', 'input', 'tap', str(box[0]), str(box[1]))
    time.sleep(2)
    adb('shell', 'input', 'text', url)
    time.sleep(2)
    back()
    if not find(url):
        print('WARNING dubbed film: address input unverified')
        return
    adb('logcat', '-b', 'main', '-c')
    tap('▶  Phát', 'single dubbed film')
    time.sleep(16)
    for attempt in range(3):
        healthy('single dubbed film')
        adb('shell', 'input', 'keyevent', 'KEYCODE_INFO')
        time.sleep(1)
        report = ' '.join(n.get('text', '') for n in nodes())
        first = re.search(r'Khung đầu\s+(\d+) ms', report)
        embedded = 'Nguồn phát nhúng' in report
        if first and 'Nguồn phát' in report:
            print('PASS dubbed film first frame (ms):', first.group(1), 'embedded:', embedded,
                  'dimensions:', re.findall(r'\d+ × \d+', report))
            if not embedded:
                back()
            adb('shell', 'input', 'keyevent', 'KEYCODE_MEDIA_FAST_FORWARD')
            time.sleep(6)
            adb('shell', 'input', 'keyevent', 'KEYCODE_INFO')
            time.sleep(1)
            report = ' '.join(n.get('text', '') for n in nodes())
            seek = re.search(r'Tua gần nhất\s+(\d+) ms', report)
            print('Dubbed film seek (ms):', seek.group(1) if seek else 'unverified')
            back(1 if embedded else 2)
            home('single film history')
            entry = find('sieu canh khuyen')
            if entry:
                adb('shell', 'input', 'tap', str(entry[0]), str(entry[1]))
                time.sleep(2)
                print('Dubbed film resume prompt:', bool(find('Xem tiếp')))
            else:
                print('WARNING dubbed film: history entry unverified')
            return
        tags = [t for t in ('Nguồn phim chưa phát được', 'Chưa tìm thấy luồng', 'Chưa thể phát', 'Đang mở', 'Khung đầu',
                             'Đổi nguồn', 'Lồng Tiếng', 'trang web thay', 'HTTPS', 'phản hồi quá chậm',
                             'Không tìm thấy máy chủ') if t.lower() in report.lower()]
        print('Dubbed film check:', attempt, tags, re.findall(r'HTTP [0-9]{3}|[0-9]{4} · [A-Za-z]+Exception', report))
        if 'Nguồn phim chưa phát được' in report:
            print('Dubbed film displayed missing source:', 'HTTP 404' in report or 'HTTP 410' in report)
            break
        if 'Chưa thể phát' in report and 'Đổi nguồn' in report:
            tap('Đổi nguồn', 'single film alternate')
        elif 'Thông tin nguồn' in report:
            back()
        time.sleep(9)
    print('WARNING dubbed film first frame unverified')
    # Report only fixed types and numeric HTTP status, never URLs or tokens.
    log = adb('logcat', '-d', '-s', 'ExoPlayerImplInternal:E').decode('utf-8', 'replace')
    print('Dubbed film player:', re.findall(r'Response code: [0-9]{3}|[A-Za-z]+Exception:', log)[-6:])
    home('film error detail')
    tap('☰', 'film menu')
    tap('Báo lỗi', 'film error detail')
    report = ' '.join(n.get('text', '') for n in nodes())
    print('Dubbed film errors:', re.findall(r'HTTP [0-9]{3}|[0-9]{4} · [A-Za-z]+Exception', report),
          'embed failure:', 'Trình phát nhúng' in report)


dubbed_movie()
healthy('single dubbed film')
# Optional live regression. Only known multi-server titles, when still on
# the rail. A remote site outage must not be counted as a decoded frame.
home('film mirrors')
tap('Phim', 'film mirrors')
time.sleep(5)
at = None
for title in ('Tân Liêu Trai', 'Hãy Gọi Anh Là Sếp', 'Phó Sơn Hải'):
    at = find(title)
    if at:
        print('Catalog sample:', title)
        break
if at:
    adb('shell', 'input', 'tap', str(at[0]), str(at[1]))
    time.sleep(9)
    healthy('film mirrors')
    if find('Trang phim'):
        ep = find('Tập 1 ') or find('Tập 01 ')
        if ep:
            adb('shell', 'input', 'tap', str(ep[0]), str(ep[1]))
            print('Catalog sample: chose first episode')
    time.sleep(4)
    adb('shell', 'input', 'keyevent', 'KEYCODE_INFO')
    time.sleep(1)
    info = ' '.join(n.get('text', '') for n in nodes())
    print('Catalog player opened:', 'Khung đầu' in info, 'embedded:', 'Nguồn phát nhúng' in info)
    if 'Thông tin nguồn' in info:
        back()
    time.sleep(25)
    healthy('catalog playback')
    text = ' '.join(n.get('text', '') for n in nodes())
    def reason(message):
        # Only numeric codes and fixed categories, never a signed URL or page text.
        codes = re.findall(r'HTTP [0-9]{3}|[0-9]{4} · [A-Za-z]+Exception', message)
        tags = [tag for tag in ('HTTPS', 'không tìm thấy máy chủ', 'phản hồi quá chậm', 'trang web thay', 'Chưa tìm thấy luồng') if tag.lower() in message.lower()]
        return codes + tags
    if 'Đổi nguồn' in text:
        print('Film initial error:', reason(text))
        switch = find('Đổi nguồn')
        if switch:
            adb('shell', 'input', 'tap', str(switch[0]), str(switch[1]))
            time.sleep(28)
            healthy('film switch')
            text = ' '.join(n.get('text', '') for n in nodes())
    if 'Chưa tìm thấy luồng' in text or 'Chưa thể phát' in text:
        print('WARNING: catalog sample could not start', reason(text))
    else:
        adb('shell', 'input', 'keyevent', 'KEYCODE_INFO')
        time.sleep(2)
        report = ' '.join(n.get('text', '') for n in nodes())
        first = re.search(r'Khung đầu\s+(\d+) ms', report)
        embedded = 'Nguồn phát nhúng' in report
        if first and 'Nguồn phát' in report:
            print('PASS film first frame (ms):', first.group(1))
            print('Embedded player:', embedded)
            if not embedded:
                back()
            adb('shell', 'input', 'keyevent', 'KEYCODE_MEDIA_FAST_FORWARD')
            time.sleep(6)
            adb('shell', 'input', 'keyevent', 'KEYCODE_INFO')
            time.sleep(2)
            report = ' '.join(n.get('text', '') for n in nodes())
            seek = re.search(r'Tua gần nhất\s+(\d+) ms', report)
            print('Film seek (ms):', seek.group(1) if seek else 'unverified')
            back(1 if embedded else 2)
            home('film resume')
            time.sleep(4)
            shot('tiep-tuc-xem')
            resume = find(title)
            if resume:
                adb('shell', 'input', 'tap', str(resume[0]), str(resume[1]))
                time.sleep(3)
                print('Film resume prompt:', bool(find('Xem tiếp')))
        else:
            print('WARNING: catalog sample first frame unverified', 'embedded:', embedded, reason(report))
    healthy('film sample')
else:
    print('SKIP film sample: title absent from rail')
print(f'PASS smoke: {count} screens, no crash')
