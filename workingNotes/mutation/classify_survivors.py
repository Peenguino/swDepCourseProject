"""Classifica i mutanti SURVIVED/NO_COVERAGE di un mutations.xml di PIT per categoria (equivalenti noti vs gap reali)."""
import sys, re, collections, xml.etree.ElementTree as ET
SRC = 'src/main/java/'
def line(cls, n):
    path = SRC + cls.split('$')[0].replace('.', '/') + '.java'
    with open(path, encoding='utf-8') as f: return f.readlines()[n - 1]
cats = collections.Counter(); examples = {}
for m in ET.parse(sys.argv[1]).getroot():
    st = m.get('status')
    if st not in ('SURVIVED', 'NO_COVERAGE'): continue
    cls, meth, n = m.findtext('mutatedClass'), m.findtext('mutatedMethod'), int(m.findtext('lineNumber'))
    d, src = m.findtext('description'), line(cls, n)
    if st == 'NO_COVERAGE': c = 'no coverage'
    elif 'Shift' in d and re.search(r'(<<|>>>?)\s*0\b', src): c = 'EQUIV shift di 0 (x << 0 / x >> 0)'
    elif 'addition with subtraction' in d and re.search(r'\+\s*0\b', src): c = 'EQUIV offset + 0'
    elif meth == 'hashCode' and 'addition with subtraction' in d: c = 'EQUIV hashCode: + -> - (contratto rispettato)'
    elif ('multiplication with division' in d or 'division with multiplication' in d) and re.search(r'\bk(E|CH)\b', src): c = 'EQUIV * / per costante 1.0 (kE, kCH)'
    elif 'conditional boundary' in d: c = 'CONDITIONALS_BOUNDARY (in gran parte equivalenti: funzioni continue al limite, clamp)'
    else: c = 'gap reale / da analizzare'
    cats[c] += 1; examples.setdefault(c, f'{cls.split(".")[-1]}.{meth}:{n} {d[:50]}')
tot = sum(cats.values())
for c, v in cats.most_common(): print(f'{v:4d} ({100*v/tot:4.1f}%)  {c}   es. {examples[c]}')
print(f'{tot:4d} totale')
