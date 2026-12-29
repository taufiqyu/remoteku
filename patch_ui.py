p = 'app/src/main/assets/remote.html'
s = open(p, encoding='utf-8').read()

def sub(nama, old, new):
    global s
    if old in s:
        s = s.replace(old, new, 1); print('OK  ', nama)
    else:
        print('LEWAT', nama)

sub('keyboard per huruf', "  if (composing) return;\n", "")
a = s.find("kb.addEventListener('compositionend'")
b = s.find("kb.addEventListener('input'")
if 0 <= a < b:
    s = s[:a] + "kb.addEventListener('compositionend', () => { composing = false; });\n" + s[b:]
    print('OK   compositionend')
sub('timeout upload', ' x.timeout = 30000;', '')

# power: pindah ke kanan atas, tahan 1 detik
i = s.find('<button id="powerFloat"')
if i >= 0:
    j = s.index('</button>', i) + 9
    btn = s[i:j].replace(' data-k="26"', '')
    s = s[:i] + s[j:]
    k = s.index('</header>')
    s = s[:k] + btn + '\n  ' + s[k:]
    s = s.replace('</style>', '.head .power-float{position:static;width:40px;height:40px;flex:none;box-shadow:none}\n</style>', 1)
    sub('tahan power', "drawApps();\napplyRemoteOrderAndVisibility();", """let powerT;
$('powerFloat').onpointerdown = e => { e.preventDefault(); powerT = setTimeout(() => { navigator.vibrate?.(60); send('k=26'); }, 1000); };
['pointerup','pointercancel','pointerleave'].forEach(n => $('powerFloat').addEventListener(n, () => clearTimeout(powerT)));
drawApps();
applyRemoteOrderAndVisibility();""")
open(p, 'w', encoding='utf-8').write(s)
