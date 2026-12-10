#!/usr/bin/env python3
"""Crea index.html (file unico, funziona offline) da src/index.src.html inlinando abcjs."""
from pathlib import Path
root = Path(__file__).resolve().parent
src = (root / 'src' / 'index.src.html').read_text(encoding='utf-8')
lib = (root / 'vendor' / 'abcjs-basic-min.js').read_text(encoding='utf-8').replace('</script>', '<\\/script>')
assert src.count('<!--ABCJS-->') == 1, 'placeholder <!--ABCJS--> mancante o duplicato'
(root / 'index.html').write_text(src.replace('<!--ABCJS-->', '<script>' + lib + '</script>'), encoding='utf-8')
print('index.html creato')
