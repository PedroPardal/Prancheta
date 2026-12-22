#!/usr/bin/env python3
"""Confere se cada foto do dados/meta.json abre mesmo no servidor da Riot."""
import concurrent.futures
import json
import pathlib
import sys
import urllib.error
import urllib.parse
import urllib.request

meta = json.loads((pathlib.Path(__file__).resolve().parent.parent / "dados" / "meta.json").read_text(encoding="utf-8"))
fotos, sem = set(), set()
icones = {f"{meta['imagens']}/tft-augment/{urllib.parse.quote(a['foto'])}" for a in meta["augments"] if a.get("foto")}
for comp in meta["comps"]:
    itens = [i for g in comp["itens"] for i in g["lista"]] + comp["componentes"]
    for pasta, coisas in (("tft-champion", comp["time"]), ("tft-item", itens)):
        for x in coisas:
            if x["foto"]:
                fotos.add(f"{meta['imagens']}/{pasta}/{x['foto']}")
            else:
                sem.add(x["nome"])


def abre(url):
    for _ in range(3):
        try:
            with urllib.request.urlopen(url, timeout=20) as r:
                return r.status == 200 and r.read(8) == b"\x89PNG\r\n\x1a\n"
        except urllib.error.HTTPError:
            return False
        except OSError:
            continue
    return False


with concurrent.futures.ThreadPoolExecutor(12) as fila:
    ruins = [u for u, ok in zip(sorted(fotos), fila.map(abre, sorted(fotos))) if not ok]
    sem_icone = [u for u, ok in zip(sorted(icones), fila.map(abre, sorted(icones))) if not ok]
print(f"{len(icones) - len(sem_icone)} de {len(icones)} ícones de augment abriram.")
for problema in sem_icone:  # o app mostra as iniciais no lugar, então só avisa
    print(f"::warning::Ícone com problema: {problema}")
print(f"{len(fotos) - len(ruins)} de {len(fotos)} fotos abriram. Sem foto indicada: {len(sem)}.")
for problema in ruins + sorted(sem):
    print(f"::warning::Foto com problema: {problema}")
sys.exit(1 if ruins or sem else 0)
