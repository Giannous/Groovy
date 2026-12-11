#!/usr/bin/env python3
"""Crea index.html (file unico, funziona offline) da src/index.src.html.
Se il sorgente contiene <!--ABCJS--> (spartito, ora tolto) ci inlinea abcjs da vendor/."""
from pathlib import Path
root = Path(__file__).resolve().parent
src = (root / 'src' / 'index.src.html').read_text(encoding='utf-8')
assert src.count('<!--ABCJS-->') <= 1, 'placeholder <!--ABCJS--> duplicato'
if '<!--ABCJS-->' in src:
    lib = (root / 'vendor' / 'abcjs-basic-min.js').read_text(encoding='utf-8').replace('</script>', '<\\/script>')
    src = src.replace('<!--ABCJS-->', '<script>' + lib + '</script>')
(root / 'index.html').write_text(src, encoding='utf-8')
print('index.html creato')
