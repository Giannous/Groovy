#!/usr/bin/env python3
"""Test end-to-end di index.html con Playwright (Chromium).

Uso:  python3 build.py && python3 tests/test_editor.py
Prerequisiti: pip install playwright && python3 -m playwright install chromium

Copre: import link Groove Scribe, modifica celle, salvataggio file
(backup), link #g= (v2 e retro-compatibilità v1), play delle parti.
"""
import base64, functools, http.server, json, re, socketserver, sys, threading, zlib
from pathlib import Path
from playwright.sync_api import sync_playwright

ROOT = Path(__file__).resolve().parent.parent
INDEX = ROOT / 'index.html'
TMP = ROOT / 'tests' / '_out'; TMP.mkdir(exist_ok=True)

# I 4 link Groove Scribe di Seven Nation Army mandati dall'insegnante (con testo in mezzo)
LINKS = """[10/12, 14:00] Amedeo: https://www.mikeslessons.com/groove/?TimeSig=4/4&Div=16&Tempo=80&Measures=1&H=|----------------|&S=|----------------|&K=|o---o---o---o---|&T1=|----------------|&T4=|o---o---o---o---|
[10/12, 14:00] Amedeo: Primo pattern
https://www.mikeslessons.com/groove/?TimeSig=4/4&Div=16&Tempo=80&Measures=1&H=|----------------|&S=|----O-------O---|&K=|o---o---o---o---|&T1=|----------------|&T4=|o---o---o---o---|
https://www.mikeslessons.com/groove/?TimeSig=4/4&Div=16&Tempo=80&Measures=2&H=|c---------------|c---------------|&S=|----------------|----------------|&K=|o---o---o---o---|o---o---o---o---|&T1=|----------------|----------------|&T4=|----o---o---o---|----o---o---o---|
https://www.mikeslessons.com/groove/?TimeSig=4/4&Div=48&Tempo=80&Measures=4&H=|c-----------c-----------c-----------c-----------|c-----------c-----------c-----------c-----------|c-----------c-----------c-------c-------c-------|c-----------c-----------c-----------c-----------|&S=|------------O-----------------------O-----------|------------O-----------------------O-----------|------------O---------------------------O-------|------------O-----------------------O-----------|&K=|o-----------o-----------o-----------o-----------|o-----------o-----------o-----------o-----------|o-----------o-----------o-------o---------------|o-----------o-----------o-----------o-----------|"""

# confronto dati indipendente dall'ordine delle chiavi
CAN = 'JSON.stringify(DATA.sections.map(s=>[s.name,s.measures.map(m=>[m.res,...INST.map(k=>m[k])])]))'
r16 = lambda s: ''.join(c + '--' for c in s)
E = '-' * 48
FITS = '''[...document.querySelectorAll('.measure')].every(b => b.scrollWidth <= b.clientWidth + 1)
  && document.documentElement.scrollWidth <= innerWidth'''
fails = []
def check(cond, msg):
    print(('  OK  ' if cond else '  FAIL ') + msg)
    if not cond: fails.append(msg)

def serve():
    class Quiet(http.server.SimpleHTTPRequestHandler):
        def log_message(self, *a): pass
    h = functools.partial(Quiet, directory=str(ROOT))
    srv = socketserver.TCPServer(('127.0.0.1', 0), h)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    return srv, f'http://127.0.0.1:{srv.server_address[1]}/index.html'

def main():
    assert INDEX.exists(), 'esegui prima: python3 build.py'
    srv, base = serve()
    with sync_playwright() as p:
        b = p.chromium.launch()
        ctx = b.new_context(viewport={'width': 412, 'height': 900}, accept_downloads=True)
        ctx.grant_permissions(['clipboard-read', 'clipboard-write'])
        errs = []
        def page(url):
            pg = ctx.new_page(); pg.on('pageerror', lambda e: errs.append(str(e)))
            pg.on('dialog', lambda d: d.accept()); pg.goto(url); pg.wait_for_timeout(400); return pg

        print('1. Editor vuoto + import link')
        pg = page(base)
        check(pg.locator('#editPanel').is_visible(), 'senza #g= si apre in modifica')
        check(pg.evaluate("document.querySelector('.logo').naturalWidth > 0 && /^data:image\\/png/.test(document.querySelector('link[rel=icon]').href)"), 'logo e icona dentro il file')
        pg.fill('#titleIn', 'Seven Nation Army')
        pg.fill('#importTxt', LINKS); pg.click('#importBtn')
        check([x['name'] for x in pg.evaluate('DATA.sections')] == ['Parte 1', 'Primo pattern', 'Parte 3', 'Parte 4'], 'nomi parti dal testo sopra i link (senza intestazione chat)')
        for i, n in enumerate(['Primo pattern', 'Secondo pattern', 'Bridge', 'Ritornello']):
            pg.fill(f'[data-secname="{i}"]', n); pg.dispatch_event(f'[data-secname="{i}"]', 'change')
        d = pg.evaluate('DATA'); ms = [m for s in d['sections'] for m in s['measures']]
        check([len(s['measures']) for s in d['sections']] == [1, 1, 2, 4], 'parti e battute importate')
        check([m['res'] for m in ms] == [16, 16, 16, 16, 16, 16, 12, 16], 'griglie: battuta 7 in terzine')
        check(ms[0]['K'] == r16('o---o---o---o---') and ms[0]['T4'] == r16('o---o---o---o---'), 'primo pattern')
        check(ms[1]['S'] == r16('----O-------O---'), 'secondo pattern: rullante accentato')
        check(ms[2]['C'][0] == 'c' and ms[2]['H'] == E and ms[2]['T4'] == r16('----o---o---o---'), 'bridge: crash nella riga Crash')
        check(ms[6]['C'] == 'c-----------c-----------c-------c-------c-------', 'ritornello battuta 7 (terzina)')
        check(pg.inner_text('[data-act="mend"]').endswith('“Primo pattern”'), 'rinomina aggiorna i pulsanti')

        print('1b. Nomi delle parti dal testo prima dei link')
        U = LINKS.split('\n')[0].split(': ', 1)[1]
        nm = page(base)
        nm.fill('#importTxt', f"prima parte believer\n{U}\n\n2 battute intro:\n{U}\n{U}\n1. Ritornello - {U}\nfine")
        nm.click('#importBtn')
        check([x['name'] for x in nm.evaluate('DATA.sections')] == ['prima parte believer', '2 battute intro', 'Parte 3', 'Ritornello'], f"nomi: {[x['name'] for x in nm.evaluate('DATA.sections')]}")

        print('1c. BPM scritto a mano')
        nm.fill('#bpmv', '132'); nm.press('#bpmv', 'Enter')
        check(nm.evaluate('[+bpm.value, stepDur()]') == [132, 60 / 132 / 12], 'BPM 132 scritto imposta la velocità')
        nm.fill('#bpmv', '500'); nm.press('#bpmv', 'Enter')
        check(nm.evaluate('[bpm.value, bpmv.value]') == ['220', '220'], 'BPM fuori limite corretto a 220')
        nm.fill('#bpm', '90')
        check(nm.input_value('#bpmv') == '90', 'lo slider aggiorna il numero')

        print('2. Modifica celle')
        cell = pg.locator('.cell[data-m="0"][data-key="H"][data-c="2"]')
        seq = []
        for _ in range(3): cell.click(); seq.append(pg.evaluate('DATA.sections[0].measures[0].H')[6])
        check(seq == ['x', 'o', '-'], f'ciclo hi-hat x→o→vuoto ({seq})')
        check(pg.locator('#tStaff, #notation').count() == 0, 'spartito tolto')

        print('3. File di backup')
        check(pg.locator('#saveStudent, #saveDraft, #shareStudent').count() == 0, 'vecchi pulsanti file rimossi')
        with pg.expect_download() as dl: pg.click('#saveBackup')
        out = TMP / 'backup.html'; dl.value.save_as(out)
        check(dl.value.suggested_filename == 'Seven_Nation_Army_backup.html', 'nome file')
        bk = page(out.as_uri())
        check(bk.evaluate('DATA.mode') == 'edit' and bk.locator('#editPanel').is_visible(), 'backup si riapre in modifica')
        check(bk.evaluate(CAN) == pg.evaluate(CAN), 'dati identici nel backup')

        print('4. Link #g=')
        pg.click('#share'); pg.wait_for_timeout(300)
        url = pg.evaluate('navigator.clipboard.readText()')
        check('#g=z' in url and len(url) < 600, f'Condividi crea link compresso ({len(url)} caratteri)')
        lk = page(url)
        check(lk.evaluate('DATA.mode') == 'player' and lk.evaluate(CAN) == pg.evaluate(CAN), 'link riaperto identico')
        lk.locator('.secplay').nth(3).click(); lk.wait_for_timeout(1000)
        check(lk.eval_on_selector_all('.measure.playing', 'e=>e.map(x=>x.id)') == ['m4'], '▶ ritornello parte dalla battuta 5')
        lk.locator('.secplay').nth(3).click()
        lk.click('#play'); lk.wait_for_timeout(500)
        check(lk.eval_on_selector_all('.measure.playing', 'e=>e.map(x=>x.id)') == ['m0'], 'Play in alto dopo ▶ parte: suona tutto dall\'inizio')
        lk.click('#play')

        print('4b. La pagina segue le battute mentre suona')
        VIS = '''(() => { const n = document.querySelector('.cell.now'), t = n && n.getBoundingClientRect().top;
          return !!n && t >= document.querySelector('header').offsetHeight && t < innerHeight - 20 })()'''
        for name, pp in (('ascolto', lk), ('modifica', pg)):
            pp.bring_to_front(); pp.evaluate("scrollTo(0, 0); bpm.value = 160; bpm.oninput()")
            pp.click('#play'); pp.wait_for_timeout(2500); seen = []
            for _ in range(8): seen.append(pp.evaluate(VIS)); pp.wait_for_timeout(400)
            last, y = pp.evaluate("[document.querySelector('.measure.playing').id, scrollY]")
            pp.click('#play'); pp.evaluate("bpm.value = 80; bpm.oninput()")
            check(sum(seen) >= 7 and last != 'm0' and y > 0, f'{name}: la pagina segue, il colpo che suona resta visibile ({sum(seen)}/8, {last})')

        print('4c. Attesa prima di partire')
        PL = "[...document.querySelectorAll('.measure.playing')].map(x => x.id)"
        lk.bring_to_front(); lk.evaluate("bpm.value = 220; bpm.oninput()"); lk.select_option('#countin', '1')
        lk.click('#play'); lk.wait_for_timeout(450)
        check(lk.is_visible('#count') and lk.inner_text('#count') in ('3', '4') and lk.evaluate(PL) == [], f"conteggio visibile, musica non ancora partita ({lk.inner_text('#count')})")
        lk.wait_for_timeout(1100)
        check(lk.is_hidden('#count') and lk.evaluate(PL) == ['m0'], 'dopo 1 battuta parte dalla battuta 1')
        lk.click('#play'); lk.select_option('#countin', '2'); lk.click('#play'); lk.wait_for_timeout(300); lk.click('#play')
        check(lk.is_hidden('#count'), 'Stop durante il conteggio nasconde il numero')
        check(page(lk.url).evaluate("countin.value") == '2', 'la scelta dell\'attesa viene ricordata')
        lk.select_option('#countin', '0'); lk.evaluate("bpm.value = 80; bpm.oninput()")

        print('4e. Cerca BPM (Deezer simulato)')
        from urllib.parse import urlparse, parse_qs
        TR = {1: ('Back In Black', 190.5), 2: ('Senza <b>dato', 0), 3: ('Back In Black (Live)', 94.2), 4: ('Back In Black', 190.5)}
        asked = []
        def dz(route):
            u = urlparse(route.request.url); qs = parse_qs(u.query); asked.append(qs.get('q', [''])[0])
            if u.path == '/search': d = {'data': [] if qs['q'][0] == 'zzz' else [{'id': i} for i in TR]}
            else: t = TR[int(u.path.split('/')[-1])]; d = {'title': t[0], 'bpm': t[1], 'artist': {'name': 'AC/DC <i>'}}
            route.fulfill(content_type='text/javascript', body=qs['callback'][0] + '(' + json.dumps(d) + ')')
        bp = ctx.new_page(); bp.on('pageerror', lambda e: errs.append(str(e)))
        bp.route('https://api.deezer.com/**', dz); bp.goto(base)
        bp.click('#bpmFind'); check('Scrivi prima il titolo' in bp.inner_text('#bpmRes') and not asked, 'senza titolo lo chiede e non cerca')
        bp.fill('#titleIn', 'Back in Black AC/DC & co'); bp.click('#bpmFind'); bp.wait_for_selector('.bpmopt')
        check(asked[0] == 'Back in Black AC/DC & co' and bp.locator('.bpmopt').count() == 2 and bp.locator('#bpmRes i').count() == 0, 'elenco senza doppioni né brani senza BPM')
        bp.locator('.bpmopt').first.click(); v = lambda: bp.evaluate("[DATA.tempo, +bpmEl.value, +bpmV.value, +document.getElementById('tempoIn').value]")
        t1 = v(); bp.click('[data-mul="0.5"]'); t2 = v(); bp.click('[data-mul="0.5"]'); t3 = v()
        check(len(set(t1)) == 1 and t1[0] in (190, 191) and len(set(t2)) == 1 and t2[0] in (95, 96) and t3[0] == 48, 'scelta e ÷2 aggiornano tutti i BPM')
        bp.click('[data-mul="0.5"]'); check(v()[0] == 48, '÷2 non esce dai limiti')
        bp.fill('#titleIn', 'zzz'); bp.click('#bpmFind'); bp.wait_for_function("bpmRes.textContent.includes('Nessun BPM')"); check(True, 'nessun risultato: avvisa')
        bp.unroute('https://api.deezer.com/**'); bp.route('https://api.deezer.com/**', lambda r: r.abort())
        bp.click('#bpmFind'); bp.wait_for_function("bpmRes.textContent.includes('non riuscita')"); check(bp.is_enabled('#bpmFind'), 'senza rete: avvisa e si può riprovare')
        bp.close()
        print('4d. Agganci per l\'app Android')
        ap = ctx.new_page(); ap.on('pageerror', lambda e: errs.append(str(e)))
        ap.add_init_script("window.CALLS = []; window.GroovyApp = { share: (t, u) => CALLS.push(['share', t, u]), saveFile: (n, h) => CALLS.push(['file', n, h]) }")
        ap.goto(url); ap.evaluate('READY'); ap.click('#modeBtn')
        ap.click('#share'); ap.wait_for_timeout(200); ap.click('#saveBackup'); calls = ap.evaluate('CALLS')
        check([c[0] for c in calls] == ['share', 'file'] and calls[0][1:] == ['Seven Nation Army', url], 'Condividi passa titolo e link all\'app')
        check(calls[1][1] == 'Seven_Nation_Army_backup.html' and 'inapp' not in calls[1][2].split('<body', 1)[1][:40], 'backup passato all\'app, pagina pulita')
        check(ap.locator('.logo').is_hidden(), 'logo nascosto nell\'app')
        # gli stessi comandi che l'app manda alla pagina, letti dal sorgente Kotlin
        kt = (ROOT / 'android/app/src/main/java/app/groovy/editor/PlayerActivity.kt').read_text(encoding='utf-8')
        cmds = re.findall(r'evaluateJavascript\(\s*"([^"]+)"', kt)
        ap.evaluate("GroovyApp.state = (l, t) => CALLS.push(['state', l, t])")
        ap.click('#play'); [ap.evaluate(c) for c in cmds]; ap.wait_for_timeout(200)
        check(len(cmds) == 2 and ap.evaluate('CALLS.at(-1)') == ['state', url, 'Seven Nation Army'] and not ap.evaluate('playing'), 'l\'app legge link e titolo, e ferma la musica quando esci')
        ap.locator('.cell[data-key="K"]').nth(1).click(); [ap.evaluate(c) for c in cmds]; ap.wait_for_timeout(200)
        check(ap.evaluate('CALLS.at(-1)[1]') != url, 'una modifica cambia il link: l\'app si accorge che non è salvata')

        print('5. Griglia senza scorrimento orizzontale')
        pg.evaluate("DATA.sections[0].measures.push(Object.assign(emptyMeasure(24), {S: 'o-'.repeat(24)}), Object.assign(emptyMeasure(48), {H: 'x'.repeat(48)})); render()")
        lk2 = page(pg.evaluate('makeLink()'))
        for w in (412, 360):
            for name, pp in (('modifica', pg), ('ascolto', lk2)):
                pp.set_viewport_size({'width': w, 'height': 800}); pp.wait_for_timeout(400)
                check(pp.evaluate(FITS), f'{w}px {name}: tutte le battute stanno nello schermo')
        check(pg.locator('#m0 .line').count() == 2 and lk2.locator('#m0 .line').count() == 1, '360px: 16esimi su 2 righe in modifica, 1 in ascolto')
        pg.set_viewport_size({'width': 1000, 'height': 800}); pg.wait_for_timeout(400)
        check(pg.locator('#m0 .line').count() == 1, 'schermo largo: battuta su una riga')
        bad = page(url[:-40])
        check(bad.locator('.msg.err').count() > 0, 'link tagliato: messaggio di errore')
        # retro-compatibilità: link v1 (riga unica piatti H con c/r)
        old = {'v': 1, 't': 'Vecchio', 'b': 80, 's': [['Misto', [[16, r16('x-x-r-r-c-x-o---'), E, r16('----O-------O---'), E, r16('o-------o-------')]]]]}
        c = zlib.compressobj(9, zlib.DEFLATED, -15); z = c.compress(json.dumps(old).encode()) + c.flush()
        v1 = page(base + '#g=z' + base64.urlsafe_b64encode(z).decode().rstrip('='))
        m = v1.evaluate('DATA.sections[0].measures[0]')
        check(m['H'][::3] == 'x-x-------x-o---' and m['C'][::3] == '--------c-------' and m['R'][::3] == '----r-r---------', 'link v1: piatti separati in Hi-hat/Crash/Ride')

        check(not errs, f'nessun errore JavaScript {errs}')
        b.close()
    srv.shutdown()
    print('\n' + ('TUTTO OK' if not fails else f'{len(fails)} TEST FALLITI'))
    sys.exit(1 if fails else 0)

if __name__ == '__main__':
    main()
