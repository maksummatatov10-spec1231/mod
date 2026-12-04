"""Минимальный парсер/редактор Java class-файлов (без внешних зависимостей)."""
import struct

class Reader:
    def __init__(s, b, o=0): s.b=b; s.o=o
    def u1(s): v=s.b[s.o]; s.o+=1; return v
    def u2(s): v=struct.unpack_from('>H',s.b,s.o)[0]; s.o+=2; return v
    def u4(s): v=struct.unpack_from('>I',s.b,s.o)[0]; s.o+=4; return v

def parse(d):
    """Возвращает dict со структурой класса и смещениями Code-атрибутов."""
    r=Reader(d); magic=r.u4(); minor=r.u2(); major=r.u2()
    cp_count=r.u2(); cp=[None]*cp_count
    i=1
    while i<cp_count:
        t=r.u1()
        if t==1:
            n=r.u2(); cp[i]=('utf8', d[r.o:r.o+n].decode('utf-8','replace')); r.o+=n
        elif t in (7,8,16,19,20): cp[i]=(t,r.u2())
        elif t in (9,10,11,12,17,18): cp[i]=(t,r.u2(),r.u2())
        elif t in (3,4): cp[i]=(t,d[r.o:r.o+4]); r.o+=4
        elif t in (5,6): cp[i]=(t,d[r.o:r.o+8]); r.o+=8; i+=1
        elif t==15: cp[i]=(t,r.u1(),r.u2())
        else: raise ValueError("bad cp tag %d at %d"%(t,i))
        i+=1
    def utf(n): return cp[n][1]
    def cname(n):
        v=cp[n]
        return utf(v[1]) if v else None
    acc=r.u2(); this=r.u2(); sup=r.u2()
    ifaces=[r.u2() for _ in range(r.u2())]
    def attrs():
        out=[]
        for _ in range(r.u2()):
            name=utf(r.u2()); ln=r.u4(); start=r.o
            out.append((name,start,ln)); r.o+=ln
        return out
    fields=[]
    for _ in range(r.u2()):
        fa=r.u2(); fn=utf(r.u2()); fd=utf(r.u2())
        fields.append({'access':fa,'name':fn,'desc':fd,'attrs':attrs()})
    methods=[]
    for _ in range(r.u2()):
        ma=r.u2(); mn=utf(r.u2()); md=utf(r.u2())
        m={'access':ma,'name':mn,'desc':md,'attrs':attrs(),'cls':cname(this)}
        methods.append(m)
    cls_attrs=attrs()
    return {'major':major,'minor':minor,'cp':cp,'access':acc,'this':cname(this),
            'super':cname(sup) if sup else None,'interfaces':ifaces,
            'fields':fields,'methods':methods,'attrs':cls_attrs,'data':d}

def code_info(d, start):
    """Разбирает Code-атрибут; возвращает dict с границами и содержимым."""
    r=Reader(d,start)
    max_stack=r.u2(); max_locals=r.u2(); code_len=r.u4(); code_start=r.o
    code=d[code_start:code_start+code_len]; r.o+=code_len
    et_len=r.u2(); et_start=r.o; et=[]
    for _ in range(et_len):
        et.append((struct.unpack_from('>H',d,r.o)[0], struct.unpack_from('>H',d,r.o+2)[0],
                   struct.unpack_from('>H',d,r.o+4)[0], struct.unpack_from('>H',d,r.o+6)[0])); r.o+=8
    sub=[]; n=r.u2()
    for _ in range(n):
        name_cp=r.u2(); ln=r.u4(); st=r.o; sub.append((name_cp,st,ln)); r.o+=ln
    return {'start':start,'max_stack':max_stack,'max_locals':max_locals,'code_len':code_len,
            'code_start':code_start,'code':code,'et':et,'et_start':et_start,
            'sub':sub,'end':r.o}

def code_attr(d, method, cp):
    for name,start,ln in method['attrs']:
        if name=='Code':
            return code_info(d,start)
    return None

def cp_utf(cp, idx):
    v=cp[idx]
    return v[1] if v and v[0]==1 else None
