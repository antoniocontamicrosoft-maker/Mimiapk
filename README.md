# Mimi Player (Android)

Music player minimalista e flat, com personalidade, feito pra o Antônio em 31/12/2026.
APK em `~/workspace/your_files/mimi-player-android/Mimi-Player.apk` (v3.0, 911 KB, Android 8+).

## Visual
Creme de fundo, tinta escura, verde-azulado/mostarda/terracota (a paleta dos reels do
@a.nunes.jus), tudo flat e desenhado à mão no Canvas: capa gerada por música com
formas de cor, disco que gira enquanto toca, frases da Mimi por faixa. Se a música
tiver capa de álbum no aparelho, ela aparece com o disco por cima.

## Funções v1
- Lê as músicas do aparelho (MediaStore, pede permissão de áudio)
- 3 demos originais embutidas (as mesmas do Mimi Player PS2)
- Play/pausa, próxima/anterior (anterior volta ao começo se já passou de 3s)
- Barra de progresso arrastável, aleatório, repetir (off/tudo/uma)
- Busca por música/artista, capa do álbum quando existe
- Continua tocando com a tela apagada/em segundo plano enquanto o processo viver;
  pausa quando outro app pega o foco de áudio

## Funções v2 (31/12/2026, depois do jogo reprovado kkkk)
- Notificação com controles (anterior, play/pausa, próxima, parar) e capa
- Tela de bloqueio com controles (MediaSession) + serviço em primeiro plano
- Lembra a última música e a posição: reabre pausado onde parou
- Pede permissão de notificação na primeira vez que toca (Android 13+)

## Funções v3 (31/12/2026)
- Abas: faixas, playlists, favoritos e álbuns (busca filtra a aba aberta)
- Playlists próprias: criar, adicionar (toque longo na música ou botão na
  playlist), tocar tudo, excluir; a fila segue a aba de onde você deu play
- Favoritos com coração na faixa atual e na lista
- Letra em tempo real via LRCLIB (internet): sincronizada quando existe,
  com a linha atual destacada, rolagem automática e toque na linha pra pular
- Disco entra deslizando e acelerando o giro quando a música começa;
  recolhe ao pausar e entra de novo na troca de faixa

## Funções v4 (31/12/2026)
- Botão Spotify: painel "mais do artista" com capas de lançamentos recentes
  e álbuns de quem está tocando (busca de capas via iTunes, sem chave);
  tocar numa imagem abre a busca daquele álbum/música no Spotify (app se
  tiver, senão navegador). Atalhos pro artista e pro álbum atual no topo.
  Painel atualiza sozinho ao trocar de faixa.

## Funções v5 (31/12/2026)
- Fim da poluição visual: duas páginas com navegação embaixo.
  "Tocando" só com capa grande, controles, letra e Spotify;
  "Biblioteca" com abas, busca e lista. Mini-player na biblioteca
  (toca pra voltar); tocar numa música leva pra página Tocando.
  Letra e painel do artista seguem como páginas próprias por cima.

## Funções v6 (31/12/2026) — estética iPod
Referência do Antônio: iPod classic prateado com adesivos de estrela,
Cover Flow na tela (Persona 3 FES) e click wheel.
- Corpo prateado, tela LCD branca com barra de título, bateria e
  Cover Flow: capa atual no centro, vizinhas inclinadas, reflexo,
  título/artista e progresso dentro da tela; disco entra sobre a capa
- Click wheel funcional: centro = play/pausa, MENU = biblioteca,
  laterais = anterior/próxima, baixo = play/pausa, girar o dedo
  no anel = volume. Estrelinhas de adesivo nos cantos e no centro
- Biblioteca estilo menu do iPod: linhas brancas, seleção azul

## Funções v7 (31/12/2026) — design aprovado no chat
Protótipo testado e aprovado no chat (sem baixar APK toda hora) virou o app:
- iPod prateado, tela LCD com Cover Flow (sem vinil — ele mandou tirar),
  click wheel de vidro fosco cinza (glassmorphism mantendo o cinza)
- Telas dinâmicas dentro da tela: Tocando, Biblioteca com abas
  (faixas/playlists/favoritos/álbuns), Letra e Spotify; MENU navega,
  girar o anel = volume ou rola a biblioteca
- Notificação com controles + tela de bloqueio (desde a v2)
- Widget de tela inicial: faixa atual + anterior/play/próxima em vidro
  cinza; tocar no corpo abre o app

## Funções v8 (01/01/2027) — vários formatos
- Biblioteca reconhece MP3, FLAC, OGG, Opus, M4A/AAC, WAV, MIDI, AMR,
  3GP e áudio em MP4 (antes só o que o Android marcava como música)
- Botão "+ arquivo" abre qualquer áudio do aparelho; arquivo aberto
  entra na biblioteca e fica salvo. Tocar num áudio no gerenciador de
  arquivos também abre no Mimi Player
- Selo do formato na lista e na tela Tocando; busca por "flac" funciona
- Reprodução assíncrona (FLAC/WAV grande não trava) e erro claro quando
  o Android não toca o formato nativamente (ex.: WMA, APE, AIFF)

## Funções v9 (01/01/2027) — play/pause, fonte e capa autorais
- Play/pause corrigido: estado preparar/tocar/pausar, foco de áudio com
  um pedido só, centro e ▶❚❚ do wheel respondem no toque, botão visível
  "▶ tocar / ❚❚ pausar" e ícone de estado no centro do wheel
- Fontes embutidas: Fraunces (títulos, logo, frase em itálico, inicial
  das capas) + Space Grotesk (interface)
- Ícone: ele achou a primeira versão feia e escolheu a opção B — só o
  click wheel de vidro sobre prata, MENU e play; adaptativo + legado (v10)
- Capas geradas autorais: 4 composições por faixa (pôr-do-sol, arcos,
  faixas/lua, grade de pontos), grão de papel, estrela e catálogo "mimi · NN"

## Funções v11–v12 (01/01/2027) — bateria real + proteção
- Bateria da telinha sincronizada com a do celular: nível, porcentagem,
  cor por faixa (verde/amarelo/vermelho) e raio quando carregando
- Proteção: assinatura própria conferida ao abrir (cópia adulterada gera
  aviso), só HTTPS (cleartext bloqueado), backup desativado, arquivo
  externo só se for áudio de verdade, serviço fechado, PendingIntents
  imutáveis, sem WebView nem código dinâmico, permissões mínimas

## Funções v13 (01/01/2027) — iPod classic fiel + pixel
Ele rejeitou Aurora/Editorial/Neon/Y2K e escolheu o iPod classic fiel,
com texto da tela em pixel grosso (Press Start 2P, pedido dele):
- Corpo branco brilhante, telinha emoldurada, barra prateada, bateria real
- Now Playing clássico: capa à esquerda, título/artista/álbum à direita
- Foto da música quando existe (álbum do aparelho ou embutida no arquivo
  importado); sem foto, imagem minimalista (círculo + inicial pixel)
- Menu com seleção azul clássica, wheel cinza liso sem estrelas
- Fontes: Press Start 2P na tela; Fraunces/Space Grotesk fora dela

## Mimi Player 2.1 (01/01/2027) — evolução completa
Fila completa persistida, equalizador 5 bandas + 8 presets, sleep timer
com fade, abas artistas/recentes/mais tocadas, cache offline de letras +
ajuste de sincronia, ajustes (temas do corpo, exportar/importar JSON),
widget com capa e hub de streaming Spotify + YouTube Music (deep link).
Relatório completo em your_files/mimi-player-android/relatorio-2.0.md.
Limitações: sem Media3/Room (build manual sem Gradle) e sem reprodução
interna de streaming (exige SDK oficial + Premium).

## Ainda não tem (ideias futuras)
Migração Gradle + Media3, managers separados, modo escuro da telinha.

## Build
Java puro, sem Gradle: `bash build.sh` (aapt2 + javac + d8 + zipalign + apksigner).
Toolchain em `~/workspace/.tools/jdk17` e `~/workspace/.tools/android-sdk`.
Chave de assinatura: `mimi.keystore` (guardar: updates precisam da mesma chave).
