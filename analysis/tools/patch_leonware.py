"""Починка Leonware/HolyClient 0.0.5: восстановление валидного байткода в 5 «вырезанных»
методах holy/ru/utils/client/ThreadFactoryProvider + снятие сломанной подписи jar."""
import sys, zipfile, struct, json, shutil, os
sys.path.insert(0, os.path.dirname(__file__))
import cf

SRC = 'analysis/leonware.jar'
DST = 'analysis/leonware-0.0.5-fixed.jar'
CLASS = 'holy/ru/utils/client/ThreadFactoryProvider.class'

def u2(v): return struct.pack('>H', v)
def u4(v): return struct.pack('>I', v)

def fix_class(data):
    """Заменяет тело «вырезанных» методов на корректный `return` без мусора."""
    k = cf.parse(data)
    for m in k['methods']:
        ci = cf.code_attr(data, m, k['cp'])
        if not ci:
            continue
        code = ci['code']
        wiped = len(code) > 1 and code[0] == 0xB1 and set(code[1:]) == {0x00}
        if not wiped:
            continue
        # валидное тело: return; без stack map frame (frames не нужны — нет ветвлений)
        payload = u2(0) + u2(ci['max_locals']) + u4(1) + b'\xb1' + u2(0) + u2(0)
    attrs = []
    for m in k['methods']:
        for name, start, ln in m['attrs']:
            if name == 'Code':
                ci = cf.code_info(data, start)
                code = ci['code']
                if len(code) > 1 and code[0] == 0xB1 and set(code[1:]) == {0x00}:
                    attrs.append((ci, m['name'] + m['desc']))
    # Code-атрибут: [name_idx u2][length u4][payload]; payload начинается с ci['start']
    real_edits = []
    for ci, label in attrs:
        name_idx_off = ci['start'] - 6
        name_idx = struct.unpack_from('>H', data, name_idx_off)[0]
        payload = u2(0) + u2(ci['max_locals']) + u4(1) + b'\xb1' + u2(0) + u2(0)
        new = u2(name_idx) + u4(len(payload)) + payload
        real_edits.append((name_idx_off, ci['end'], new))
    real_edits.sort()
    out = bytearray(); pos = 0
    for a, b, rep in real_edits:
        out += data[pos:a]; out += rep; pos = b
    out += data[pos:]
    return bytes(out), [l for _, l in attrs]

def main():
    src = zipfile.ZipFile(SRC)
    patched, labels = fix_class(src.read(CLASS))
    print("исправлено методов:", len(labels))
    for l in labels: print("   ", l)

    # проверка: класс должен парситься и не иметь вырезанных тел
    k = cf.parse(patched)
    bad = [m['name'] for m in k['methods']
           if (ci := cf.code_attr(patched, m, k['cp'])) and len(ci['code']) > 1
           and ci['code'][0] == 0xB1 and set(ci['code'][1:]) == {0x00}]
    assert not bad, bad

    manifest = (b"Manifest-Version: 1.0\r\n"
                b"Created-By: Leonware patch (signature stripped)\r\n"
                b"Fabric-Jar-Type: classes\r\n\r\n")

    mod = json.loads(src.read('fabric.mod.json').decode('utf-8'))
    mod['version'] = '1.0.1'
    new_mod = json.dumps(mod, indent='\t', ensure_ascii=False).encode('utf-8')

    replaced = {CLASS: patched, 'fabric.mod.json': new_mod, 'META-INF/MANIFEST.MF': manifest}
    skipped = {'META-INF/ANDROID.RSA', 'META-INF/ANDROID.SF'}

    with zipfile.ZipFile(DST, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as out:
        for info in src.infolist():
            n = info.filename
            if n in skipped:
                continue
            data = replaced.get(n, src.read(n))
            zi = zipfile.ZipInfo(n, date_time=info.date_time)
            zi.compress_type = zipfile.ZIP_DEFLATED
            zi.external_attr = info.external_attr
            out.writestr(zi, data)
    print("готово:", DST, os.path.getsize(DST), "байт")

if __name__ == '__main__':
    main()
