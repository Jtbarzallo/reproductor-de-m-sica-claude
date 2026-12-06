"""Juega el mapa en el navegador: (a) jugador perfecto; (b) jugador humano con error de ±40 ms."""
import asyncio, json, random
from playwright.async_api import async_playwright
RUTA = "file:///home/claude/reproductor-de-m-sica-claude/ritmo.html"
JS_TOCA = """
(args) => new Promise(res => {
  const [pasos, errorMs] = args;
  const rnd = (() => { let s = 7; return () => (s = (s * 16807) % 2147483647) / 2147483647; })();
  const gauss = () => { let u = 0; for (let i = 0; i < 6; i++) u += rnd(); return (u - 3) / Math.sqrt(0.5); };
  const cola = pasos.map(([t, lane, dur]) => ({t: t + (errorMs ? gauss() * errorMs / 1000 : 0), lane, dur, hecho: false}));
  const tick = () => {
    const t = songTime();
    for (const p of cola) {
      if (!p.hecho && t >= p.t) { p.hecho = true; presionar(p.lane); if (p.dur > 0) setTimeout(() => soltar(p.lane), p.dur * 1000); }
    }
    if (!finished && t < lastEnd + 3) requestAnimationFrame(tick); else res({score, stats: {...stats}, maxCombo, notas: chart.length});
  };
  requestAnimationFrame(tick);
})
"""
async def jugar(pg, mapa, error_ms):
    await pg.evaluate("() => { cancion = null; mapaExterno = null; }")
    await pg.evaluate("(m) => { mapaExterno = m; }", mapa)
    await pg.evaluate("() => { document.getElementById('inicio').style.display='none'; }")
    await pg.set_input_files("#archivo", "/home/claude/ritmo_chart/guitarra_separada.wav")
    await pg.wait_for_function("() => typeof chart !== 'undefined' && chart.length > 0 && running", timeout=20000)
    await pg.evaluate("() => { mapaExterno = null; }")  # ya se usó el mapa en la carga siguiente
    return await pg.evaluate(JS_TOCA, [mapa, error_ms])

async def main():
    mapa = json.load(open("/home/claude/ritmo_chart/mapa_guitarra_separada.json"))
    async with async_playwright() as pw:
        b = await pw.chromium.launch(args=["--autoplay-policy=no-user-gesture-required"])
        for nombre, err in [("perfecto", 0), ("humano ±40 ms", 40)]:
            pg = await b.new_page(viewport={"width": 400, "height": 780})
            errores = []; pg.on("pageerror", lambda e: errores.append(str(e)))
            await pg.goto(RUTA)
            await pg.evaluate("(m) => { mapaExterno = m; }", mapa)
            await pg.set_input_files("#archivo", "/home/claude/ritmo_chart/guitarra_separada.wav")
            await pg.wait_for_function("() => running === true", timeout=20000)
            await pg.wait_for_timeout(300)
            res = await pg.evaluate(JS_TOCA, [mapa, err])
            print(f"{nombre}: puntaje {res['score']} | {res['stats']} | combo máx {res['maxCombo']} | notas {res['notas']} | errores {errores}")
            await pg.close()
        await b.close()
asyncio.run(main())
