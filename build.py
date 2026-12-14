#!/usr/bin/env python3
"""Crea index.html (file unico, funziona offline) da src/index.src.html.
- {{assets/...}} viene sostituito con l'immagine inserita come data: URI (logo, icone).
- Se il sorgente contiene <!--ABCJS--> (spartito, ora tolto) ci inlinea abcjs da vendor/."""
import base64, re
from pathlib import Path
root = Path(__file__).resolve().parent
src = (root / 'src' / 'index.src.html').read_text(encoding='utf-8')
MIME = {'.png': 'image/png', '.webp': 'image/webp', '.svg': 'image/svg+xml', '.jpg': 'image/jpeg'}
def asset(m):
    f = root / m.group(1)
    return f'data:{MIME[f.suffix]};base64,' + base64.b64encode(f.read_bytes()).decode()
src = re.sub(r'\{\{(assets/[\w.\-]+)\}\}', asset, src)
assert src.count('<!--ABCJS-->') <= 1, 'placeholder <!--ABCJS--> duplicato'
if '<!--ABCJS-->' in src:
    lib = (root / 'vendor' / 'abcjs-basic-min.js').read_text(encoding='utf-8').replace('</script>', '<\\/script>')
    src = src.replace('<!--ABCJS-->', '<script>' + lib + '</script>')
(root / 'index.html').write_text(src, encoding='utf-8')
print('index.html creato')
