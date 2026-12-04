"""Генерирует V.class — крошечный верификатор: грузит класс по имени, JVM проверяет байткод.

Использование:  java -Xverify:all -cp <dir|jar> V <binary/class/Name>
Успех = класс прошёл верификацию (или упал на <clinit>, что тоже значит «верификация пройдена»).
"""
import struct, sys

def u1(v): return struct.pack('>B', v)
def u2(v): return struct.pack('>H', v)
def u4(v): return struct.pack('>I', v)
def utf(s): b=s.encode(); return u1(1)+u2(len(b))+b

def build():
    cp=[]; idx={}
    def add(key, data):
        if key in idx: return idx[key]
        cp.append(data); idx[key]=len(cp); return len(cp)
    def utf8(s): return add(('u',s), utf(s))
    def cls(name):
        n=utf8(name); return add(('c',name), u1(7)+u2(n))
    def nat(n,d): a=utf8(n); b=utf8(d); return add(('nt',n,d), u1(12)+u2(a)+u2(b))
    def fld(c,n,d): return add(('f',c,n,d), u1(9)+u2(cls(c))+u2(nat(n,d)))
    def mth(c,n,d): return add(('m',c,n,d), u1(10)+u2(cls(c))+u2(nat(n,d)))
    def string(s): return add(('s',s), u1(8)+u2(utf8(s)))

    this_c=cls('V'); super_c=cls('java/lang/Object')
    out_f=fld('java/lang/System','out','Ljava/io/PrintStream;')
    println=mth('java/io/PrintStream','println','(Ljava/lang/String;)V')
    forname=mth('java/lang/Class','forName','(Ljava/lang/String;)Ljava/lang/Class;')
    main_n=utf8('main'); main_d=utf8('([Ljava/lang/String;)V')
    code_n=utf8('Code'); ok_s=string('VERIFIED'); fail_s=string('FAILED')

    # main: aload_0 / iconst_0 / aaload / invokestatic forName / pop / getstatic out / ldc ok / invokevirtual println / return
    code=bytes([0x2a,0x03,0x32])+bytes([0xb8])+u2(forname)+bytes([0x57,0xb2])+u2(out_f)+bytes([0x12,ok_s,0xb6])+u2(println)+bytes([0xb1])
    code_payload=u2(3)+u2(1)+u4(len(code))+code+u2(0)+u2(0)
    code_attr=u2(code_n)+u4(len(code_payload))+code_payload

    out=b'\xca\xfe\xba\xbe'+u2(0)+u2(65)+u2(len(cp)+1)+b''.join(cp)
    out+=u2(0x0021)+u2(this_c)+u2(super_c)+u2(0)+u2(0)          # access, this, super, ifaces, fields
    out+=u2(1)+u2(0x0009)+u2(main_n)+u2(main_d)+u2(1)+code_attr  # один метод main
    out+=u2(0)                                                    # class attributes
    return out

if __name__=='__main__':
    open(sys.argv[1],'wb').write(build())
    print("written", sys.argv[1])
