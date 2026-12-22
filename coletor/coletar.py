#!/usr/bin/env python3
"""Gera dados/meta.json a partir da API oficial da Riot.

Comps, itens e notas saem das partidas ranqueadas de elo alto.
A API não informa quais augments cada jogador pegou, então os augments de cada comp
saem das regras em curadoria.json (trait, estilo, tipo de dano e itens) e podem ser
ajustados na mão no mesmo arquivo.

Uso:  RIOT_KEY=RGAPI-... python3 coletor/coletar.py
Só usa a biblioteca padrão do Python 3.9+.
"""
import argparse
import collections
import concurrent.futures
import datetime
import json
import os
import pathlib
import re
import sys
import threading
import time
import unicodedata
import urllib.error
import urllib.parse
import urllib.request

AQUI = pathlib.Path(__file__).resolve().parent
REGIAO = {"br1": "americas", "na1": "americas", "la1": "americas", "la2": "americas",
          "euw1": "europe", "eun1": "europe", "tr1": "europe", "kr": "asia", "jp1": "asia"}
RANQUEADA = 1100
RIOT_BASE = os.environ.get("RIOT_BASE", "https://{host}.api.riotgames.com")
# sem identificação, o servidor da Riot recusa o pedido (erro 1010) antes mesmo de olhar a chave
QUEM_SOMOS = "Prancheta/0.2 (+https://github.com/PedroPardal/Prancheta)"
DDRAGON = os.environ.get("DDRAGON_BASE", "https://ddragon.leagueoflegends.com")

# itens que mostram o papel do campeão (comparados pelo fim do id, que não muda com o set)
TANQUE = {"GargoyleStoneplate", "WarmogsArmor", "SpiritVisage", "Crownguard", "SteadfastHeart",
          "SunfireCape", "BrambleVest", "DragonsClaw", "Evenshroud", "ProtectorsVow",
          "IonicSpark", "Redemption"}
AD = {"InfinityEdge", "Deathblade", "LastWhisper", "KrakensFury", "GuinsoosRageblade",
      "Bloodthirster", "SteraksGage", "TitansResolve", "EdgeOfNight", "StrikersFlail",
      "GiantSlayer", "RedBuff"}
AP = {"JeweledGauntlet", "RabadonsDeathcap", "ArchangelsStaff", "SpearOfShojin", "BlueBuff",
      "Morellonomicon", "VoidStaff", "NashorsTooth", "HextechGunblade", "AdaptiveHelm"}


def curto(ident):
    """TFT_Item_InfinityEdge, DA_InfinityEdge e afins viram InfinityEdge."""
    return re.split(r"_", ident)[-1]


def limpo(ident):
    """DA_KSante19, TFT19_KSante e KSante19 viram ksante, para casar ids de fontes diferentes."""
    return re.sub(r"^(da|tft\d*)_|item_|component_|\d+|_", "", ident.lower())


def sem_acento(s):
    s = unicodedata.normalize("NFKD", s).encode("ascii", "ignore").decode()
    return re.sub(r"[^a-z0-9]+", "-", s.lower()).strip("-")


# ---------- rede ----------

class ChaveRecusada(Exception):
    pass


def conferir_chave(riot, regiao):
    """Para antes de começar, dizendo se o problema é a chave ou o acesso ao TFT."""
    testes = {"geral": "/lol/status/v4/platform-data", "TFT": "/tft/status/v1/platform-data",
              "ranking do TFT": "/tft/league/v1/challenger"}
    erros = {}
    for nome, caminho in testes.items():
        try:
            riot.pedir(regiao, caminho, **({"queue": "RANKED_TFT"} if "league" in caminho else {}))
            print(f"Chave: {nome} ok", file=sys.stderr)
        except ChaveRecusada as e:
            erros[nome] = str(e)
            print(f"Chave: {nome} recusado. {e}", file=sys.stderr)
    if any("1010" in e for e in erros.values()):
        sys.exit("O servidor da Riot barrou o coletor antes de olhar a chave (erro 1010). A chave não é o problema.")
    if len(erros) == len(testes):
        sys.exit("A Riot recusou a chave em tudo: ela venceu, foi trocada por outra ou foi colada errada. "
                 "Gere uma nova em developer.riotgames.com e atualize o segredo RIOT_KEY.")
    if "ranking do TFT" in erros:
        sys.exit("A chave é válida, mas não tem acesso ao ranking do TFT.")


class Riot:
    """Cliente com os limites da chave pessoal: 20 por segundo e 100 a cada 2 minutos."""

    def __init__(self, chave):
        self.chave = chave
        self.usos = collections.defaultdict(collections.deque)
        self.travas = collections.defaultdict(threading.Lock)

    def _esperar(self, host):
        fila = self.usos[host]
        while True:
            agora = time.monotonic()
            while fila and agora - fila[0] > 121:
                fila.popleft()
            if len(fila) >= 98:
                time.sleep(121 - (agora - fila[0]) + 0.05)
            elif len(fila) >= 18 and agora - fila[-18] < 1.05:
                time.sleep(1.05 - (agora - fila[-18]))
            else:
                fila.append(agora)
                return

    def pedir(self, host, caminho, **filtros):
        url = RIOT_BASE.format(host=host) + caminho
        if filtros:
            url += "?" + urllib.parse.urlencode(filtros)
        for tentativa in range(5):
            with self.travas[host]:
                self._esperar(host)
            try:
                req = urllib.request.Request(url, headers={"X-Riot-Token": self.chave, "User-Agent": QUEM_SOMOS})
                with urllib.request.urlopen(req, timeout=20) as r:
                    return json.load(r)
            except urllib.error.HTTPError as e:
                if e.code in (401, 403):
                    raise ChaveRecusada(f"erro {e.code} em {host}{caminho.split('/by-puuid')[0]}: "
                                        + e.read(300).decode("utf-8", "replace"))
                if e.code == 404:
                    return None
                if e.code == 429:
                    time.sleep(int(e.headers.get("Retry-After", 10)) + 1)
                    continue
                time.sleep(2 ** tentativa)
            except (urllib.error.URLError, TimeoutError):
                time.sleep(2 ** tentativa)
        return None


def ddragon(caminho):
    with urllib.request.urlopen(DDRAGON + caminho, timeout=30) as r:
        return json.load(r)


def nomes_oficiais():
    """Nomes em português do Brasil, iguais aos do jogo."""
    versao = ddragon("/api/versions.json")[0]
    tabela = {}
    for tipo in ("champion", "item", "trait", "augments"):
        bruto = ddragon(f"/cdn/{versao}/data/pt_BR/tft-{tipo}.json")["data"]
        # o id exato vem por último, para vencer quando dois ids ficam iguais depois de limpos
        tabela[tipo] = {limpo(v["id"]): v for v in bruto.values()}
        tabela[tipo].update({v["id"].lower(): v for v in bruto.values()})
    return versao, tabela


def achar(tipo, ident, nomes):
    return nomes[tipo].get(ident.lower()) or nomes[tipo].get(limpo(ident)) or {}


def foto_de(tipo, ident, nomes):
    imagem = achar(tipo, ident, nomes).get("image", {})
    return imagem.get("icon") or imagem.get("full") or ""  # icon é o retrato; full, a arte inteira


def item_pronto(ident, nomes):
    return {"nome": nome_de("item", ident, nomes), "foto": foto_de("item", ident, nomes)}


# ---------- partidas ----------

def baixar_partidas(riot, regioes, jogadores, por_jogador, dias):
    desde = int(time.time()) - dias * 86400
    def da_regiao(regiao):
        partidas = {}
        cluster = REGIAO[regiao]
        puuids = []
        for liga in ("challenger", "grandmaster", "master"):
            resposta = riot.pedir(regiao, f"/tft/league/v1/{liga}", queue="RANKED_TFT") or {}
            entradas = sorted(resposta.get("entries", []), key=lambda e: -e.get("leaguePoints", 0))
            puuids += [e["puuid"] for e in entradas if e.get("puuid")]
            if len(puuids) >= jogadores:
                break
        for puuid in puuids[:jogadores]:
            ids = riot.pedir(cluster, f"/tft/match/v1/matches/by-puuid/{puuid}/ids",
                             count=por_jogador, startTime=desde) or []
            for mid in ids:
                if mid in partidas:
                    continue
                m = riot.pedir(cluster, f"/tft/match/v1/matches/{mid}")
                if m:
                    partidas[mid] = m["info"]
        print(f"{regiao}: {len(partidas)} partidas", file=sys.stderr)
        return partidas

    # o limite da Riot é por servidor, então as regiões podem baixar ao mesmo tempo
    todas = {}
    with concurrent.futures.ThreadPoolExecutor(len(regioes)) as fila:
        for partidas in fila.map(da_regiao, regioes):
            todas.update(partidas)
    return list(todas.values())


def so_do_patch_atual(partidas):
    ranqueadas = [p for p in partidas if (p.get("queue_id") or p.get("queueId")) == RANQUEADA]
    if not ranqueadas:
        return [], 0, ""

    def patch(p):
        m = re.search(r"(\d+)\.(\d+)", p.get("game_version", ""))
        return (int(m[1]), int(m[2])) if m else (0, 0)

    atual = max((p.get("tft_set_number", 0), patch(p)) for p in ranqueadas)
    escolhidas = [p for p in ranqueadas if (p.get("tft_set_number", 0), patch(p)) == atual]
    if atual[1] == (0, 0):
        print(f"AVISO: a API não disse o patch (game_version = {escolhidas[0].get('game_version')!r}).", file=sys.stderr)
        return escolhidas, atual[0], ""
    return escolhidas, atual[0], "%d.%d" % atual[1]


# ---------- comps ----------

def itens_de(unidade):
    return [i for i in unidade.get("itemNames", []) if i and "EmptyBag" not in i]


def carregador(unidades):
    """O campeão com mais itens de dano. Sem ninguém com 2 ou mais, o time não entra na conta."""
    def dano(u):
        return sum(curto(i) in AD or curto(i) in AP for i in itens_de(u))
    melhor = max(unidades, key=lambda u: (dano(u), u.get("tier", 1), u.get("rarity", 0)), default=None)
    return melhor if melhor and dano(melhor) >= 2 else None


def trait_principal(traits):
    ativas = [t for t in traits if t.get("tier_current", 0) > 0 and t.get("num_units", 0) >= 2]
    ativas.sort(key=lambda t: (-t.get("num_units", 0), -t.get("style", 0), t["name"]))
    return ativas[0]["name"] if ativas else ""


def agrupar(partidas):
    grupos = collections.defaultdict(list)
    for p in partidas:
        for time_ in p.get("participants", []):
            c = carregador(time_.get("units", []))
            if c:
                grupos[(c["character_id"], trait_principal(time_.get("traits", [])))].append(time_)
    return grupos


def juntar_parecidas(grupos):
    """Junta grupos com quase o mesmo time: o carregador e a trait mudam, mas a comp é uma só."""
    juntas = []
    for chave, times in sorted(grupos.items(), key=lambda g: (-len(g[1]), g[0])):
        if len(times) < 5:
            continue
        presenca = collections.Counter(i for t in times for i in {u["character_id"] for u in t["units"]})
        nucleo = {i for i, _ in presenca.most_common(8)}
        parecida = max(juntas, key=lambda j: len(j[1] & nucleo) / len(j[1] | nucleo), default=None)
        if parecida and len(parecida[1] & nucleo) / len(parecida[1] | nucleo) >= 0.7:
            parecida[2].extend(times)
        else:
            juntas.append((chave, nucleo, list(times)))  # o maior grupo dá o nome
    return {chave: times for chave, _, times in juntas}


def tabuleiro(base, carry, itens, linha_de_frente):
    """Sugere as casas pela função de cada um: a API da Riot não informa a posição das unidades."""
    frente = [i for i in base if i != carry and (
        limpo(i) in linha_de_frente or any(curto(x) in TANQUE for x, _ in itens[i].most_common(2)))]
    tras = [i for i in base if i != carry and i not in frente]
    casas = {carry: (0 if limpo(carry) in linha_de_frente else 3, 6)}
    livres_frente = [(0, c) for c in (3, 2, 4, 1, 5, 0)] + [(1, c) for c in (3, 2, 4)]
    livres_tras = [(3, c) for c in (5, 4, 0, 1, 3, 2)] + [(2, c) for c in (6, 0, 5)]
    casas.update(zip(frente, livres_frente))
    casas.update(zip(tras, livres_tras))
    return casas


def nota(posicao, total):
    """Pela posição na lista: sempre há poucas S, mesmo quando todas as comps vão bem."""
    f = posicao / total
    return "S" if f < 0.15 else "A" if f < 0.45 else "B" if f < 0.8 else "C"


def custo_de(ident, nomes, unidade=None):
    c = achar("champion", ident, nomes).get("cost") or achar("champion", ident, nomes).get("tier")
    if c:
        return int(c)
    return {0: 1, 1: 2, 2: 3, 4: 4, 6: 5}.get((unidade or {}).get("rarity"), 0)


def nome_de(tipo, ident, nomes):
    achado = achar(tipo, ident, nomes)
    return achado["name"] if achado else re.sub(r"(?<=[a-z])(?=[A-Z])", " ", curto(ident))


def resumir(chave, times, nomes, linha_de_frente):
    carry, trait = chave
    n = len(times)
    # puxa amostra pequena para a média do jogo (4,5), para 40 partidas de sorte não virarem nota S
    media = (sum(t["placement"] for t in times) + 30 * 4.5) / (n + 30)

    presenca = collections.Counter()
    estrelas = collections.Counter()
    exemplo = {}
    itens = collections.defaultdict(collections.Counter)
    traits = collections.Counter()
    for t in times:
        for ident, u in {u["character_id"]: u for u in t["units"]}.items():
            presenca[ident] += 1
            estrelas[ident] += u.get("tier", 1) >= 3
            exemplo[ident] = u
            itens[ident].update(itens_de(u))
        traits.update(x["name"] for x in t.get("traits", []) if x.get("tier_current", 0) > 0)

    nivel = round(sum(t.get("level", 8) for t in times) / n)
    base = [i for i, _ in presenca.most_common(max(7, min(nivel, 9)))]
    if carry not in base:
        base[-1] = carry
    base.sort(key=lambda i: (i != carry, -sum(itens[i].values())))

    custo = custo_de(carry, nomes, exemplo[carry])
    if estrelas[carry] / n >= 0.4 and custo <= 3:
        estilo, texto = "reroll", f"Reroll de custo {custo}"
    elif sum(t.get("level", 8) >= 9 for t in times) / n >= 0.5:
        estilo, texto = "fast9", f"Fast 9, custo {custo}"
    else:
        estilo, texto = "fast8", f"Fast 8, custo {custo}"

    usados = [curto(i) for i, _ in itens[carry].most_common(5)]
    dano = "ap" if sum(i in AP for i in usados) > sum(i in AD for i in usados) else "ad"

    listas = []
    for ident in base:
        if sum(itens[ident].values()) >= 1.5 * presenca[ident] and len(listas) < 3:
            listas.append({"quem": nome_de("champion", ident, nomes),
                           "lista": [item_pronto(i, nomes) for i, _ in itens[ident].most_common(3)]})
    casas = tabuleiro(base, carry, itens, linha_de_frente)

    def unidade(i):
        u = {"nome": nome_de("champion", i, nomes), "custo": custo_de(i, nomes, exemplo[i]),
             "foto": foto_de("champion", i, nomes), "linha": casas[i][0], "coluna": casas[i][1]}
        if estrelas[i] / presenca[i] >= 0.5:
            u["estrelas"] = 3
        return u

    nome = nome_de("champion", carry, nomes)
    if trait:
        nome += " " + nome_de("trait", trait, nomes)
    return {
        "id": sem_acento(nome), "nome": nome, "nota": "", "estilo": texto,
        "partidas": n, "media": round(media, 2),
        "top1": round(100 * sum(t["placement"] == 1 for t in times) / n, 1),
        "top4": round(100 * sum(t["placement"] <= 4 for t in times) / n, 1),
        "time": [unidade(i) for i in base], "origem_posicao": "sugerida",
        "itens": listas, "componentes": [], "dicas": [],
        "_perfil": {"estilo": estilo, "dano": dano, "custo": custo,
                    "traits": {t.lower() for t, q in traits.items() if q / n >= 0.6},
                    "itens": {i for u in base for i in map(curto, dict(itens[u].most_common(3)))},
                    "campeoes": {i.lower() for i in base}},
    }


# ---------- augments ----------

def pontos(regra, perfil):
    """Quanto um augment combina com a comp. None = não serve."""
    total = regra.get("geral", 0)
    if regra.get("trait"):
        if not any(t.endswith(regra["trait"].lower()) for t in perfil["traits"]):
            return None
        total += 4
    for campo, valor in (("estilo", 2), ("dano", 2), ("custo", 2)):
        aceitos = regra.get(campo)
        if aceitos is None:
            continue
        if perfil[campo] not in (aceitos if isinstance(aceitos, list) else [aceitos]):
            return None
        total += valor
    if set(regra.get("itens", [])) & perfil["itens"]:
        total += 2
    return total


def recomendar(comp, curadoria, nomes):
    perfil = comp.pop("_perfil")
    ajuste = curadoria.get("comps", {}).get(comp["id"], {})
    fora = set(ajuste.get("tirar", []))
    achados = {}
    for ident, regra in curadoria["augments"].items():
        p = pontos(regra, perfil)
        if p is not None and p >= 2 and ident not in fora:
            achados[ident] = p
    for ident in ajuste.get("incluir", []):
        achados[ident] = max(achados.get(ident, 0), 2)
    for ident in ajuste.get("prioridade", []):
        achados[ident] = 99
    achados = {i: p for i, p in achados.items() if i in curadoria["augments"]}
    # até 5 por raridade: no jogo as três opções vêm da mesma
    por_raridade = collections.defaultdict(list)
    def ordem(x):
        return -x[1], curadoria["augments"].get(x[0], {}).get("geral", 0), x[0]
    for ident, p in sorted(achados.items(), key=ordem):
        r = curadoria["augments"].get(ident, {}).get("raridade", "")
        if len(por_raridade[r]) < 5:
            por_raridade[r].append((ident, p))
    escolhidos = [x for lista in por_raridade.values() for x in lista]
    comp["augments"] = [{"id": i, **({"prioridade": True} if p >= 4 else {})} for i, p in escolhidos]
    for campo in ("nome", "nota", "componentes", "dicas"):
        if ajuste.get(campo):
            comp[campo] = ajuste[campo]
    comp["componentes"] = [item_pronto(i, nomes) for i in comp["componentes"]]
    # posição escolhida na mão: {"Qiyana": [0, 6]}, linha 0 = frente, coluna 0 = esquerda
    posicoes = ajuste.get("posicoes")
    if posicoes:
        for u in comp["time"]:
            u["linha"], u["coluna"] = posicoes.get(u["nome"], (-1, -1))
        casas = [(u["linha"], u["coluna"]) for u in comp["time"] if u["linha"] >= 0]
        if len(set(casas)) < len(casas):
            print(f"AVISO: {comp['id']} tem dois campeões na mesma casa.", file=sys.stderr)
        comp["origem_posicao"] = "curada"


def notas_dos_augments(comps, curadoria):
    """Nota pelo peso das comps que usam o augment. Uma "nota" escrita na curadoria vence."""
    peso = collections.Counter()
    for c in comps:
        for a in c["augments"]:
            peso[a["id"]] += {"S": 3, "A": 2, "B": 1}.get(c["nota"], 0.5) * (2 if a.get("prioridade") else 1)
    ordem = [i for i, _ in peso.most_common()]
    notas = {}
    for pos, ident in enumerate(ordem):
        f = pos / max(1, len(ordem))
        notas[ident] = "S" if f < 0.15 else "A" if f < 0.5 else "B" if f < 0.8 else "C"
    for ident, regra in curadoria["augments"].items():
        if regra.get("nota"):
            notas[ident] = regra["nota"]
    return notas


def main():
    arg = argparse.ArgumentParser(description="Gera o meta.json pela API da Riot")
    arg.add_argument("--regioes", default="br1,kr,euw1")
    arg.add_argument("--jogadores", type=int, default=120, help="por região")
    arg.add_argument("--por-jogador", type=int, default=10, help="partidas por jogador")
    arg.add_argument("--dias", type=int, default=4)
    arg.add_argument("--minimo", type=int, default=60, help="times para a comp entrar")
    arg.add_argument("--maximo", type=int, default=25, help="comps no arquivo")
    arg.add_argument("--saida", default=str(AQUI.parent / "dados" / "meta.json"))
    op = arg.parse_args()

    chave = os.environ.get("RIOT_KEY")
    if not chave:
        sys.exit("Falta a chave: RIOT_KEY=RGAPI-... python3 coletor/coletar.py")
    regioes = [r.strip() for r in op.regioes.split(",") if r.strip()]
    for r in regioes:
        if r not in REGIAO:
            sys.exit(f"Região desconhecida: {r}. Use: {', '.join(REGIAO)}")

    curadoria = json.loads((AQUI / "curadoria.json").read_text(encoding="utf-8"))
    versao, nomes = nomes_oficiais()
    for ident, regra in list(curadoria["augments"].items()):
        if ident.lower() not in nomes["augments"]:
            print(f"AVISO: {ident} não existe na Data Dragon {versao}: ficou de fora.", file=sys.stderr)
            del curadoria["augments"][ident]
        elif regra.get("trait") and not any(t.endswith(regra["trait"].lower()) for t in nomes["trait"]):
            print(f"AVISO: {ident} usa a trait {regra['trait']}, que não existe. Corrija na curadoria. "
                  f"Traits: {', '.join(sorted({v['id'] for v in nomes['trait'].values() if '19' in v['id']}))}", file=sys.stderr)
    riot = Riot(chave.strip())
    conferir_chave(riot, regioes[0])
    brutas = baixar_partidas(riot, regioes, op.jogadores, op.por_jogador, op.dias)
    partidas, numero_set, patch = so_do_patch_atual(brutas)
    if curadoria.get("set") and numero_set and curadoria["set"] != numero_set:
        print(f"AVISO: a curadoria é do set {curadoria['set']} e as partidas são do set {numero_set}. "
              "Revise coletor/curadoria.json.", file=sys.stderr)

    grupos = {k: v for k, v in juntar_parecidas(agrupar(partidas)).items() if len(v) >= op.minimo}
    if not grupos:
        sys.exit(f"Só {len(partidas)} partidas do patch atual: nenhuma comp chegou a {op.minimo} times. "
                 "O arquivo antigo foi mantido.")
    frente = {limpo(i) for i in curadoria.get("linha_de_frente", [])}
    comps = sorted((resumir(k, v, nomes, frente) for k, v in grupos.items()),
                   key=lambda c: c["media"])[:op.maximo]
    vistos = collections.Counter()
    for posicao, c in enumerate(comps):
        c["nota"] = nota(posicao, len(comps))
        # ids não podem se repetir
        vistos[c["id"]] += 1
        if vistos[c["id"]] > 1:
            c["id"] += f"-{vistos[c['id']]}"
        recomendar(c, curadoria, nomes)

    sem_foto = {u["nome"] for c in comps for u in c["time"] if not u["foto"]}
    if sem_foto:
        print(f"AVISO: sem foto na Data Dragon: {', '.join(sorted(sem_foto))}", file=sys.stderr)

    notas = notas_dos_augments(comps, curadoria)
    catalogo = []
    for ident, regra in curadoria["augments"].items():
        catalogo.append({"id": ident, "nome": nomes["augments"][ident.lower()]["name"],
                         "raridade": regra["raridade"], "nota": notas.get(ident, "C"),
                         "efeito": regra.get("efeito", "")})
    meta = {"versao": 1, "set": numero_set, "patch": curadoria.get("patch") or patch,
            "atualizado": datetime.date.today().isoformat(), "origem": "coletor",
            "imagens": f"https://ddragon.leagueoflegends.com/cdn/{versao}/img",
            "partidas": len(partidas), "augments": catalogo, "comps": comps}
    saida = pathlib.Path(op.saida)
    saida.parent.mkdir(parents=True, exist_ok=True)
    temp = saida.with_suffix(".tmp")
    temp.write_text(json.dumps(meta, ensure_ascii=False, indent=1), encoding="utf-8")
    temp.replace(saida)
    print(f"{len(partidas)} partidas, {len(comps)} comps, {len(catalogo)} augments em {saida}")


if __name__ == "__main__":
    try:
        main()
    except ChaveRecusada as erro:
        sys.exit(f"A Riot parou de aceitar a chave no meio da coleta. {erro}")
