# Prancheta

Bolha flutuante para Android com comps e augments de TFT. O jogador ordena as comps por Top 1, Top 4 ou colocação média, escolhe uma e vê o tabuleiro, os augments e os itens dela por cima do jogo.

## Pastas

- `app/`: o app, em Java, sem bibliotecas externas.
- `coletor/coletar.py`: gera `dados/meta.json` com partidas da API oficial da Riot.
- `coletor/curadoria.json`: regras de augments e ajustes feitos na mão. Depois de mexer nele, rode **Coletar dados** marcando "Refazer só os augments": leva segundos e não usa a chave.
- `coletor/raridades.json`: raridade de cada augment, porque a Data Dragon não traz.
- `docs/`: página do app e o `riot.txt` da verificação.
- `.github/workflows/`: gera o app e roda o coletor pelo GitHub.
- `loja/icone-512.png`: ícone para a Play Store.

## De onde vem cada dado

| Dado | Origem |
|---|---|
| Comps, itens, nota, Top 1, Top 4 e colocação média | Partidas ranqueadas de Challenger a Mestre (API da Riot) |
| Nomes em português e fotos | Data Dragon, da Riot. O app baixa cada foto uma vez e guarda no celular |
| Posicionamento | Sugerido pela função de cada campeão, ou escolhido na mão em `curadoria.json`: a API da Riot não informa a posição das unidades |
| Augments de cada comp | Regras de `curadoria.json`; para o resto do set, o coletor deduz pela descrição oficial. A API da Riot não informa augments |
| Nota do augment | `coletor/notas.json`: de S a D, sem depender da comp. Média própria das listas de TFTAnalytics, METAsrc e TFT Academy. Pode mudar qualquer letra na mão e rodar **Coletar dados** com "Refazer só os augments". Não se atualiza sozinha: revise a cada patch |

O `app/src/main/assets/meta.json` que vem no zip (e não vai para o GitHub) tem **dados de teste**, com números e posicionamentos do MetaTFT e augments de TFT Academy e TFTAnalytics. Não publique com ele. O pacote da loja se recusa a compilar enquanto o arquivo estiver marcado como teste.

## Antes de publicar

1. Registre o app em https://developer.riotgames.com e peça a chave. A chave de desenvolvimento serve para testar, mas vence em 24 horas.
2. No GitHub, crie o secret `RIOT_KEY` e rode **Coletar dados**. Quando ele termina, **Gerar app** roda sozinho e deixa o APK de teste em Releases. Com a chave pessoal, ligue o agendamento em `coletor.yml`.
3. Revise `curadoria.json` com a sua opinião sobre os augments e, nas comps principais, preencha `posicoes`.
4. O app baixa os dados do endereço em `url_dados` (`app/src/main/res/values/strings.xml`), que já aponta para o `dados/meta.json` deste repositório. Se mudar o nome do repositório, troque lá também.
5. Crie a chave de assinatura, guarde uma cópia e cadastre `KEYSTORE_B64`, `KEYSTORE_SENHA` e `KEYSTORE_ALIAS`. Rode **Gerar app** marcando a opção da loja.
6. No Play Console, declare o serviço em primeiro plano do tipo `specialUse` (o texto está no manifesto) e publique uma política de privacidade.

## O que não pode entrar no app

Regras da Riot para produtos de TFT (https://developer.riotgames.com/docs/tft):

- Ler a tela, a memória ou o estado da partida.
- Sugerir jogada com base no que está acontecendo na partida.
- Mostrar o que os adversários estão jogando.

## Notas

A nota vem da posição da comp na lista por colocação média: as 15% melhores são S. Comps com pelo menos 70% do mesmo time são juntadas.

## Mudar de set

Atualize `set` e os augments em `curadoria.json`. O coletor avisa quando um augment ou trait deixou de existir.
