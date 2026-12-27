# CLAUDE.md

Lido no início de cada sessão. Em conflito entre uma instrução antiga do chat e este arquivo, vale este arquivo. Decisão nova que mude algo aqui entra neste arquivo no mesmo commit. Segue o documento de estrutura de 20/11/2026.

## Projeto
Intruphon — app Android leve e sem rastreamento para baixar mídia de links. O app é livre: o usuário decide o que baixa.
- Tipo: público · Público-alvo: global
- Nome nos arquivos: `intruphon` (ex: intruphon_v0.1.0.apk; título da Release: "Intruphon v0.1.0")

## Mantenedor
- Nome: rilclesaraiva · Contato: saraivarilcle@gmail.com
- Apoio: https://buymeacoffee.com/saraivarilcle · Licença: GPL-3.0
- País (assinatura): BR
- Segredos ficam em: Google Drive (pasta privada Intruphon/)
- Repositório GitHub: https://github.com/rilclesaraiva/Intruphon

## Stack
- Stack: Kotlin + Jetpack Compose (Material 3)
- Build: `./gradlew assembleRelease` · Testes: `./gradlew testDebugUnitTest`
  (wrapper no repositório; a versão do Gradle, 8.9, mora só em `gradle/wrapper/gradle-wrapper.properties`;
  os arquivos do wrapper vieram do repositório do BoomListener, do mesmo mantenedor, porque o proxy da
  sessão bloqueia `services.gradle.org`)
- Mapa: core → `app/src/main/java/com/intruphon/app/core` · data → `.../data` · features → `.../features`
- Versão: `gradle.properties` (`APP_VERSION`, único lugar; `versionName` lê dali) · lida no CI por `VERSION_CMD` · versões das libs só em `gradle/libs.versions.toml` · `versionCode` = número da execução do CI (`GITHUB_RUN_NUMBER`) e `BuildConfig.BUILD` mostra o build na tela Sobre e nas notas de download
- Versionamento: SemVer (regra; o número é calculado pelo [Unreleased], nunca escolhido)
- Release: `./gradlew assembleRelease` → `app/build/outputs/apk/release/*.apk`
- Pacote (Android): `com.intruphon.app`, fixo · R8 ativo no release (sem ofuscação), nunca desligar
- Ícone: `app/src/main/res/drawable/ic_launcher_foreground.xml` (+ `ic_launcher_monochrome.xml` para o ícone temático) + `values/ic_launcher_background.xml`, só muda se o mantenedor pedir. Desenho: intruso espiando atrás de um funil de 3 barras, uma cor (#C7DDE8) sobre #0C1620, um pouco maior que a zona segura de propósito. O Sobre desenha o mesmo ícone em Compose (`features/about/AboutIcon.kt`, formas em coordenadas da arte + `ART_K/ART_TX/ART_TY`) e o anima: olha esquerda, direita, para o usuário e assenta no funil; toca ao abrir o Sobre e a cada toque. Mudou o desenho, atualizar os dois
- minSdk 29 (ícone vetorial adaptativo sem PNG de fallback; pasta pública sem permissão de armazenamento)
- Sobre: entrada própria nos ajustes (versão e build lidos do build, código-fonte, novidades,
  issues, privacidade, termos, licenças (as três abrem no navegador, nunca viram tela do app) e convite de apoio ao repositório), conforme a seção 9.1
  do estrutura-vibe-coding
- Atualizações: sim, via Releases públicas (`GET /repos/rilclesaraiva/Intruphon/releases/latest`).
  Consulta ao abrir e no máximo a cada 10 min ao voltar, com ETag; "Agora não" só na
  sessão; sino adia 1 semana / 1 mês ou pula a versão; controles em Ajustes → Sistema
- Versões de AGP/Kotlin/Compose foram escolhidas sem poder consultar os repositórios
  (rede bloqueada na sessão); o CI é a primeira prova de que compilam.

## Arquitetura
Três papéis: core (config, tema M3 Expressive, LinkExtractor, `ImageMemory` (tamanho dos caches de imagem em KB), `core/ui`: PageHeader, botão flutuante, cartões de seção, `Motion` (molas nomeadas), `AppSheet` (única forma de abrir sheet), `OptionRow` (opção que abre na própria linha), `Selection` (estado de seleção testado), `Keyboard` (campo perde o foco quando o teclado fecha)), data (net: OkHttpDownloader; media: MediaRepository com NewPipeExtractor; download: DownloadEngine (fila, StateFlow), HttpFileDownloader (OkHttp em partes de 10 MiB + MediaStore), MediaDownloader (executa o Plan: direto, M4A limpo ou junção vídeo+áudio no cache), MediaMuxing (MediaMuxer), Mp4Tags (tags iTunes em M4A/MP4), Id3v2 + Mp3Encoder (MediaCodec decodifica, LAME em Java codifica), CoverArt (capa quadrada) e MediaPreview (capa/duração da aba Downloads), `data/settings` (AppSettings: só Wi-Fi, downloads simultâneos), `data/stats` (SpeedLog: velocidade por formato/qualidade, só no aparelho + logcat `IntruphonSpeed`), `data/net/NetworkKind`, `data/update` (UpdateRepository: última Release pública do GitHub com ETag, escolhas do sino; SemVer e política de quando avisar), DownloadService (primeiro plano, dataSync), DownloadNotifications e DownloadStore com a lista em SharedPreferences), features (home, search = busca por nome, about = Sobre, settings (início só com categorias + páginas Aparência, Downloads e Sistema), update = painel de atualização, download = sheet de formatos com mínima/máxima, downloads = biblioteca).
Entradas: `IntruphonApp` (inicia o DownloadEngine), `MainActivity` (app: pilha de páginas abertas a partir da Home (Downloads, Ajustes e suas categorias, Sobre), cada uma em `SaveableStateProvider`, com o voltar preditivo; monta o aviso de atualização) e `ShareActivity` (destino do compartilhar; tema translúcido; link: só mostra a sheet de formatos por cima do app de origem; texto sem link: abre a página Busca da `MainActivity`). A sheet de formatos vive em `features/download` e é usada pelas duas entradas; `home` e `downloads` só recebem callbacks (a entrada abre a sheet, também para "tentar de novo").
Pastas no aparelho: `Download/Intruphon/Audio` e `Download/Intruphon/Video`, gravadas via MediaStore pelo próprio app (sem permissão de armazenamento no Android 10+). Em Ajustes o usuário pode escolher outra pasta (seletor de pastas do Android, `ACTION_OPEN_DOCUMENT_TREE`, permissão persistente; `data/download/SaveLocation` cria Audio/Video lá, apaga e indexa); se a permissão se perder, volta ao padrão. Downloads simultâneos: um limite para Wi-Fi e outro para dados móveis (1 a 10), vale o da conexão atual. Permissões: INTERNET, ACCESS_NETWORK_STATE (Wi-Fi e log de velocidade), POST_NOTIFICATIONS (pedida ao tocar em Download no Android 13+; o download segue se negar), FOREGROUND_SERVICE e FOREGROUND_SERVICE_DATA_SYNC. O DownloadManager do sistema foi abandonado (ficava em "Waiting").
Dependências justificadas: java-lame vendorizado em `app/src/main/java/net/sourceforge/lame` (LGPL, port Java do LAME; o Android não tem encoder MP3 e assim não há biblioteca nativa; licença em `third_party/java-lame`), NewPipeExtractor (extração, GPL-3.0 como o projeto), OkHttp (o extrator exige um cliente HTTP do app), coroutines (carga fora da thread principal), desugar_jdk_libs_nio (o extrator exige abaixo do Android 13).
R8: as classes do extrator e do Rhino ficam com `-keep` em `proguard-rules.pro` (reflexão e JS embutido); o R8 continua ligado.
Sem SDKs de anúncio ou analytics. Chamadas de rede do app além do link do usuário: Releases do GitHub (atualização), a foto de perfil do GitHub (tela Sobre) e o título e a miniatura do link pelo oEmbed do YouTube (`data/media/LinkPreview`, um pedido leve ao mesmo site do link, só para a sheet de formatos parecer pronta antes; autorizado pelo mantenedor em 2026-12-05) e o nome, a capa e o artista de um link de faixa do Spotify, lidos do oEmbed do Spotify e da página de embed da faixa (`open.spotify.com/embed/track/<id>`; `data/media/SpotifyLinks`, `SpotifyEmbed` e `SpotifyPage`, sem conta nem chave; o áudio nunca vem do Spotify: "artista título" é buscado no YouTube Music e o resultado do mesmo artista abre a sheet de formatos; autorizado pelo mantenedor em 2026-12-08).

## Interface (regras do mantenedor)
- Material 3 Expressive: formas grandes e arredondadas, tipografia marcante, movimento com mola.
- Nunca barra superior fixa (nem TopAppBar, nem abas no topo) e nunca barra inferior. O título de cada
  página rola com o conteúdo e fica sempre ao lado do botão flutuante, nunca por baixo dele.
  Exceção: barras de busca podem ser fixas no topo, como no YouTube (2026-11-24); a regra vale para barras de título. Em dúvida se algo é barra de busca ou de título, perguntar ao mantenedor.
- A Home é única: link, botão Download e, abaixo, o histórico breve dos downloads recentes, com "Ver
  todos" para a página Downloads. Ajustes, Downloads e Sobre são páginas abertas a partir da Home.
- Botão de ajustes flutuante no canto superior direito da Home; nas outras páginas, no canto
  superior esquerdo fica o botão flutuante de voltar. Os dois são levemente translúcidos e pertencem à
  própria página (deslizam com ela, nunca ficam fixos sobre a tela inteira). Todas as páginas da pilha
  ficam compostas com `key(página)`, para não perder rolagem nem miniaturas.
- Home: os recentes enchem a tela até o fim (a quantidade que cabe no aparelho, mínimo 3); tocar fora do campo tira o foco; sem texto de dica; o campo do link tem botão de colar à direita, que vira X (limpar tudo) quando há texto.
- Voltar preditivo (opção em Ajustes → Aparência, ligada por padrão; só existe no Android 14+ (API 34): abaixo disso a chave aparece cinza, desligada e desativada, com a descrição "Precisa do Android 14 ou mais novo", sem apagar a escolha guardada (2026-12-25); `enableOnBackInvokedCallback` no
  manifesto): só em páginas abertas a partir da Home. No gesto, a página atual acompanha o dedo para a
  direita com sombra e cantos que arredondam até 28 dp logo no começo; a anterior aparece por baixo,
  deslocada 20% para a esquerda, com véu escuro de 32% que clareia ao arrastar. Ao soltar, a página
  termina de sair (`AppMotion.SHORT`) e a troca acontece sem nova animação; ao cancelar, volta ao
  lugar. O botão de voltar toca a mesma saída. Toque durante uma animação nunca é descartado: conclui a anterior na hora e começa a nova (abrir depressa uma categoria logo após Ajustes, ou voltar duas vezes seguidas, funciona sem esperar); só o toque na mesma página que já está abrindo é ignorado, e nada abre enquanto o dedo arrasta o gesto. Com a opção desligada,
  o voltar comum faz a mesma saída sem acompanhar o dedo. A tela de aviso de atualização trata o voltar
  à parte ("Agora não"). A duração segue a escala de animação do sistema (2026-11-24: antes a ignorava; o mantenedor pediu que siga).
- Excluir um download pergunta: remover só da lista ou apagar também do aparelho. Apagar do aparelho
  usa o pedido de exclusão do próprio sistema (sem permissão de armazenamento).
- Toda página lembra a posição em que foi deixada (rolagem e campos) ao sair e voltar, em qualquer
  lugar do app. A entrada envolve cada página em `SaveableStateProvider`; a página guarda rolagem e
  campos com `rememberScrollState`, `rememberLazyListState` ou `rememberSaveable`. Página nova só
  entra se seguir isso.
- Busca por nome: texto sem link na Home (o botão vira "Buscar") abre a página Busca (`features/search/SearchScreen`, aberta pela entrada como as outras páginas); o texto compartilhado sem link vai pela `ShareActivity`, que abre a `MainActivity` (`launchMode="singleTask"`, extra `EXTRA_SEARCH`, `onNewIntent`) em vez de uma sheet. A página é como a do YouTube: campo fixo no topo, ao lado do botão de voltar (exceção da regra de barra fixa: é barra de busca); com o campo em edição lista pesquisas parecidas (`MediaRepository.suggestions`, só YouTube); ao enviar a busca lista os resultados em abas em pílula, Todos (padrão), Vídeos e Músicas (`MediaRepository.search`, primeira página); Todos junta as duas buscas (`data/media/SearchMerge`: um vídeo, uma música, alternando; faixa nas duas listas aparece uma vez, como música) e só nele cada item leva a pílula Áudio ou Vídeo; deslizar o dedo para os lados troca de aba como carrossel (`core/ui/TabPager`: só a lista move, a próxima segue o dedo e solta com mola; título e pílulas ficam parados durante o gesto e rolam para fora junto com a lista; `TabPills` desenha o destaque deslizante). Tocar num resultado abre a `DownloadSheet` pela entrada; link digitado na busca vai direto à sheet. Só compilado pelo CI; não provado no aparelho.
- Home (2026-11-24): sem cabeçalho com ícone do app nem texto de apresentação (o mantenedor recusou: redundante com o campo); o campo é uma cápsula com o botão redondo (Buscar/Download) dentro; faixa "Baixando (N)" com o funil de 3 barras (`core/ui/FunnelProgress`) acima dos recentes, abre a página Baixando.
- Home: o campo tem sempre a mesma altura, com ou sem foco; o rótulo ("Cole o link aqui ou o nome de uma música") é uma linha pequena que nunca quebra; a tecla Enter do teclado faz o mesmo que o botão (buscar ou baixar), e na página Busca ela envia a busca.
- Tentar de novo (2026-12-25): tocar numa falha (ou "Tentar de novo" no painel) repete a escolha que ela tinha (`DownloadRecord.format` e `optionId`, `DownloadEngine.retry`, `matchSaved`) sem abrir a sheet: o item vira "esperando", o link é relido e a mesma opção entra na fila; só abre a sheet se a falha não lembra a escolha (entrada antiga, item de playlist não lido) ou a leitura nova não tem opção igual; leitura que falha deixa a falha como estava (conexão). "Repetir em outro formato" no painel (⋮ ou segurar; em falhas e concluídos) abre a sheet. Download concluído apaga as falhas da mesma coisa (mesmo link, tipo, qualidade e extensão: `sameDownload`). Só compilado pelo CI; não provado no aparelho.
- Download de endereço do YouTube usa o User-Agent do cliente que o gerou, pelo `c=` do endereço (`data/net/StreamUserAgent`: VISIONOS, ANDROID, IOS, como o próprio extrator faz; outro endereço fica com o do app); o registro de 403 anota o User-Agent usado (2026-12-25, hipótese para o 403 intermitente: não provada).
- Download com HTTP 403 (2026-12-11): tenta uma vez de novo com o link relido do site, ignorando a leitura guardada (`MediaRepository.reload`, mesma escolha por id ou formato+qualidade); só 403, só uma vez. Só compilado pelo CI; não provado no aparelho.
- Link de busca do YouTube / YouTube Music (`/search?q=`, `/results?search_query=`, 2026-12-16): não é download; `LinkExtractor.firstUrl` o ignora e `searchQuery` devolve as palavras, então Home, compartilhar e Busca abrem a página Busca com o termo. Só compilado pelo CI; não provado no aparelho.
- Playlist: link de playlist (`/playlist?list=`) abre a sheet de playlist (itens com miniatura e duração, selecionar todos, um formato para a lista toda); cada item é lido e enfileirado em ordem pelo `DownloadEngine.enqueueAll`.
- Downloads: abas em pílula no topo da lista (Todos, padrão; Áudio; Vídeo), e deslizar o dedo para os lados troca de aba como carrossel (`core/ui/TabPager` + `TabPills`, o mesmo da Busca: só a lista move, título e pílulas ficam parados no gesto; cada aba tem a própria rolagem); um cartão "Baixando (N)" agrupa os ativos e abre a página Baixando (cancelar um ou todos); falhas ficam numa seção no topo; capa aparece já durante o download. Download concluído mostra só "Concluído" (nunca "Salvo em…" nem aviso de tags e capa). Detalhes (⋮ → Detalhes) é um passo do painel (ações → Detalhes, `features/downloads/DetailsStep`, lido do arquivo por `data/download/FileDetails`): local, formato, tamanho, duração, taxa de bits, taxa de amostragem, resolução e quadros (vídeo), modificado em, link de origem.
- Tela cheia: as páginas desenham atrás das barras do sistema (sem barra sólida); cabeçalho e rodapé respeitam os insets.
- Ajustes: a página inicial tem só as categorias (Aparência, Downloads, Sistema, cada uma com ícone de cor
  própria e uma linha-resumo) e, embaixo, "Sobre o Intruphon"; nada solto. Cada categoria é uma página aberta
  a partir dela (pela entrada). Toda opção mora numa categoria; se nenhuma serve, perguntar. Aparência: tema,
  cores do sistema, voltar preditivo, idioma. Downloads: só Wi-Fi, limites simultâneos, pasta. Sistema:
  Atualizações (verificar, mostrando a versão; avisos: normal, 1 semana, 1 mês) e registro de velocidade.
  Opção com lista de escolhas abre na própria linha (`ExpandableOptionRow` + `ChoiceRow`), começa fechada
  e com mola; opção que precisa de explicação ou de uma janela do sistema (pasta) usa o painel de baixo.
- Idiomas: inglês (padrão), espanhol e português do Brasil, seguindo o idioma do Android. Em Ajustes há
  um botão de idioma que abre a tela de idioma do app do próprio Android (Android 13+; antes disso, a
  tela de idioma do sistema). Todo texto novo entra nos três arquivos de strings (`values`, `values-es`,
  `values-pt-rBR`).
- Sobre: ícones das linhas como no outro app do mantenedor (código, selo, inseto, cadeado, artigo,
  coração) e a foto do GitHub do desenvolvedor (baixada e guardada no cache; sem foto, um ícone).
- Sheet de formatos enquanto lê o link: já mostra o título e a miniatura (oEmbed, uns 0,3 s) e linhas cinza no lugar dos formatos; depois a lista real entra e a altura anima com mola (2026-12-05: o mantenedor quer a impressão de que tudo já está lá; a leitura em si leva 1,5 a 2,3 s no extrator, medido).
- Link de faixa do Spotify (`open.spotify.com/track/...`, 2026-12-08): a `DownloadSheet` lê nome e capa pelo oEmbed e o artista pela página de embed (`SpotifyEmbed`: dados `"artists"`, links `/artist/`, fim do título da página; lidas juntas), mostra artista e capa na sheet enquanto procura, busca "artista título" em Músicas (depois Vídeos; depois só o título) e segue com o primeiro resultado do mesmo artista e de duração parecida (±7 s, `SpotifyPage.pickMatch`; a duração vem dos dados do embed), senão o primeiro do mesmo artista, senão o primeiro de todos, como um link do YouTube. As tags do arquivo de áudio vêm do Spotify (título, artista, ano de lançamento e a capa maior do embed; álbum = título, que o embed não traz; `SpotifyPage.applyTags`), não do vídeo achado (mantenedor, 2026-12-09: com uma versão ao vivo vinham o título longo do upload, o ano do upload e um quadro do vídeo); o link de origem guardado continua o do YouTube. Só faixa; álbum e playlist do Spotify e links `spotify.link` ainda não. O app nunca acessa áudio do Spotify e os textos públicos não dizem o contrário. O oEmbed não traz artista e a página da faixa devolve só o shell do player, sem tags (os dois provados no aparelho em 2026-12-08; só com o título vinham versões de outros artistas). O embed traz artista (dados `"artists"`, links `/artist/` e título da página), duração e data de lançamento: provado no aparelho em 2026-12-08, com a faixa da Patricia Janečková. A página traz um token de acesso anônimo do player dela: o app nunca o usa e o registro o oculta. O registro também anota os candidatos da busca e o escolhido, com o motivo. Só compilado pelo CI; não provado no aparelho.
- Pop-up de download como o do SnapTube: duas opções de áudio e duas de vídeo (a mínima e a máxima);
  o resto só em "Mais formatos". O botão Download fica sempre visível.

- Memória de posição: página que sai da pilha de vez (voltar) esquece rolagem e campos (`pages.removeState`); só lembra enquanto outra página aberta a partir dela está por cima.
- Downloads: toque na linha abre (falha tenta de novo); segurar ou ⋮ abre o painel inferior; toque só na capa inicia a seleção (pílulas no topo: fechar+contagem, selecionar todos+mais; o botão de voltar some); sem botões "Abrir"/"Excluir arquivo". Excluir: pergunta remover da lista ou apagar do aparelho, depois janela própria de confirmação (o Android não mostra a dele para arquivos do próprio app).
- Painel em passos (`core/ui/BottomPanelFlow`): o passo atual desliza para a direita e some, o próximo chega do mesmo lado com mola leve; do 2º passo em diante há um mini botão voltar no canto superior esquerdo (e o voltar do sistema) que desfaz o passo do mesmo jeito. O painel tem a altura do passo mostrado (no máx. 70% da tela) e cresce ou encolhe com mola ao trocar de passo, sem espaço vazio embaixo. Downloads usa: ações → excluir? → confirmação.
- Janelas: nunca no meio da tela (sem AlertDialog); tudo sobe de baixo com `core/ui/BottomPanel` + `PanelAction`. Toda sheet usa `core/ui/AppSheet`, nunca `ModalBottomSheet` direto: o voltar desce o painel com a animação normal (sem a de encolher do sistema) e `dragOnlyFromTop` deixa só a faixa do puxador arrastar (usado na playlist, para não perder a seleção). Arquivo já apagado por fora: só "remover da lista" (checado de novo ao abrir o painel/fluxo de exclusão).
- Cores (2026-11-24): o tema escuro tem superfícies cinza neutras, sem tom azul (o mantenedor não quer o app todo azul); o azul gelo do ícone é só destaque. Cada ícone de linha (Ajustes, Sobre) tem cor própria (`RowTone`: roxo, azul, verde, âmbar, verde-água, rosa, vermelho), como no BoomListener.
- Sheets: a altura de toda `AppSheet` anima com mola (`animateContentSize` dentro dela); conteúdo que muda de tamanho nunca pula.
- Movimento: tudo que se move usa as molas nomeadas de `AppMotion` (`spatial`, `fastSpatial`, `effects`), com os valores do M3 Expressive escritos ali porque o Material 3 fixado não tem `MotionScheme`; nenhum número solto nas telas. Única exceção: a saída de página (`AppMotion.SHORT`, tween fixo, para o gesto, o botão e o voltar terminarem iguais).
- Seleção em lista: estado em `core/ui/Selection` (testado); a tela só liga as ações. Campo de texto leva `clearFocusWhenKeyboardCloses()`.
- Imagens: os caches (miniaturas e capas) são medidos em KB de imagem, 1/16 da memória do app (`ImageMemory`), não por número de itens.
- Playlist: itens indisponíveis são sondados antes, aparecem escurecidos com "!" e são ignorados em silêncio.

## Regras de estrutura
- Feature não importa outra feature; o compartilhado sobe para core/data.
- Navegação entre features passa pela entrada (rotas registradas lá).
- Banco, APIs e arquivos só via data. Core sem regra de negócio.
- Seguir as convenções da stack. Nenhuma dependência nova sem justificar; antes de usar uma versão nova, conferir na documentação oficial que ela existe e o que exige.
- Dados da pessoa já guardados (lista de downloads, ajustes): mudança de formato sempre com migração escrita e testada; nunca apagar dados para "começar limpo".

## Fluxo de trabalho
- Uma tarefa por vez, mudanças pequenas. Não refatorar fora do escopo.
- Tudo direto na `main`: sem branches (`wip/`, `feature/`…) e sem PR. Cada push
  gera o build para vistoria. Se o ambiente exigir commit ao parar, é na `main`.
- Rodar build e testes antes do push quando o ambiente permitir. Se a sessão não
  consegue compilar (ex: nuvem sem SDK ou sem acesso às dependências), o CI é a
  única prova, e a IA diz isso em vez de afirmar que testou.
- Só dizer que terminou quando o CI daquele commit passar no GitHub.
  CI vermelho é corrigido antes de qualquer tarefa nova. Quando falha, o CI posta o erro como
  comentário no commit: `gh api repos/rilclesaraiva/Intruphon/commits/<sha>/comments`.
- Todo pedido vira tarefa na lista de tarefas da sessão (a ferramenta de tarefas, não a memória), antes
  de começar: um item por pedido, mesmo pequeno. Antes de dizer que terminou, reler a mensagem original e
  conferir item por item. O que ficar pendente vai para *Contexto atual* (ou vira issue).
- Registrar toda mudança em [Unreleased] no CHANGELOG. Ler só o topo dele (até a primeira versão
  publicada); arquivos de `changelog/` só se o mantenedor perguntar sobre uma versão antiga.
- Bug que a IA não consegue reproduzir: log primeiro, correção depois. Pedir o registro (ou criar um modo
  de registrar) antes de mexer no código; só chamar de causa o que o log sustentar, o resto é hipótese e é
  dito como hipótese. Perguntar se outro app tem o mesmo sintoma (pode ser do sistema).
- Achados de revisão ficam em `ACHADOS.md` (fora deste arquivo), com o resultado ao lado quando provados
  ("provado / refutado / corrigido", data e commit), sem apagar. Não agir sobre eles sem o mantenedor pedir.
- Lógica de `data/` e estados de tela com regra própria ganham teste unitário; o que só se prova no aparelho
  é dito como não testado.
- Preferir remover a acumular: o que não é usado sai.
- Na dúvida, perguntar. Nunca inventar API.
- Bloqueio de segurança do ambiente (proxy, permissão, leitura de credencial) nunca
  é contornado: o passo vai para o CI ou para o mantenedor.

## Release (regra absoluta)
- Só com confirmação explícita do mantenedor citando a versão
  ("confirmo release v1.2.0"), na conversa.
  "Ok", "beleza" ou silêncio não contam.
- A versão é calculada pela regra de versionamento. Número pedido fora da regra:
  explicar o número certo e esperar a confirmação com ele.
- Passos após a confirmação: (0) revisão com contexto limpo: um subagente lê só este arquivo e o diff desde o
  último release e aponta falhas de segurança, quebra das regras de estrutura e itens do CHANGELOG que não
  estão no código; o mantenedor decide entre lançar assim ou corrigir antes (o que exige novo build e nova
  vistoria); o que ficar sem correção e sem prova vai para `ACHADOS.md`. (1) mover [Unreleased] para `## [X.Y.Z] - data`. (2) se o CHANGELOG.md passar de 300 linhas,
  mover as versões anteriores (menos a nova) para `changelog/vA-vB.md`, que nunca mais muda, e terminar o CHANGELOG.md com `## [Earlier versions]` e o link para `changelog/` (o título impede o link de entrar nas notas da Release); deixar um `[Unreleased]` vazio. (3) subir
  `APP_VERSION` em `gradle.properties` (o `versionCode` vem do número da execução do CI e só sobe; não passar
  a calculá-lo da versão, porque o v0.1.0 já saiu com o número da execução e um valor menor impediria a
  atualização). (4) commit `chore(release): vX.Y.Z` na main.
- Sem confirmação: nada de bump de versão ou mover [Unreleased].
- A IA nunca cria tag nem Release: o commit `chore(release): vX.Y.Z` na main basta,
  e o CI cria a tag e publica quando vê versão nova com seção no CHANGELOG.
- Toda atualização vai para os artefatos do Actions (build para vistoria) e a IA
  avisa com o link da execução do workflow `CI` **daquele commit**: conferir o nome e o commit antes de mandar, nunca a do "pages build and deployment", que também aparece na lista quando `docs/` muda. O mantenedor vistoria e só então pede o release público.
- Ferramenta temporária de teste ou diagnóstico (registro de log, botão de teste) nunca sai em release pública: antes do commit de release ela é removida por inteiro, o que gera nova build e nova vistoria.
- Entre a vistoria e o commit de release, só mudam versão e CHANGELOG; mudou código, nova vistoria.

## Segredos
- Nunca commitar chaves, keystores, senhas ou .env.
- Secrets de assinatura: a IA gera e envia os arquivos direto ao mantenedor, sem
  nunca ler ou exibir o conteúdo. O mantenedor guarda no Google Drive (pasta privada).
  Nunca no repo, nunca escritos no texto do chat.
- Cadastrar secrets no GitHub é sempre tarefa manual do mantenedor.

## Idioma
- README e CHANGELOG: inglês (global).
- Textos visíveis do app sempre nos arquivos de idioma, nunca escritos no código.

## Projeto público
- README com a seção de transparência sobre IA (nunca remover) e, no fim, a de
  apoio e contato com os dados de *Mantenedor*.
- No app: nunca citar doação ou pagamento. Só "Quer apoiar o projeto? Entre no
  repositório do projeto" com link para o repo.
- Páginas legais em `docs/` (privacidade, termos, licenças), publicadas no GitHub Pages e
  linkadas no README e no app.
- Coleta nova (SDK, permissão, chamada de rede, cookie) → atualizar a política
  no mesmo commit. Biblioteca nova → `docs/licenses.md` no mesmo commit.
- Nenhuma afirmação sem respaldo: o que README, loja e páginas legais dizem
  precisa ser verdade no código. Na dúvida, não afirmar.
- Uso do app: o mantenedor não definiu restrição de direitos autorais; README, loja e app não afirmam
  que o uso é só para conteúdo próprio, livre ou com permissão. Nunca prometer ou sugerir contornar
  proteções de terceiros.

## Limites do produto (não mudam)
- Sem SDKs de anúncio ou analytics. Sem permissão de armazenamento (pasta pública via MediaStore ou seletor de pastas). Chamadas de rede além do link do usuário: só as Releases do GitHub (atualização), a foto de perfil do GitHub (Sobre) o oEmbed do YouTube (título e miniatura do link, 2026-12-05, autorizado pelo mantenedor) e o oEmbed e a página de embed do Spotify (nome, capa e artista de um link de faixa, 2026-12-08, autorizado pelo mantenedor). Mudar algo aqui só com o mantenedor.

## Decisões mantidas (não propor mudar sem o mantenedor pedir)
- `versionCode` = número da execução do CI (2026-11-15): o v0.1.0 já saiu assim, e um valor menor impediria a atualização; não passar a derivá-lo da versão.

## Decisões recusadas (não propor de novo sem o mantenedor pedir)
Toda ideia recusada (da IA ou de usuário) entra aqui no mesmo commit, com data e motivo. Antes de propor algo, conferir esta lista.
- Cabeçalho fixo de lista e barra de rolagem rápida, do BoomListener (2026-11-20): o mantenedor não os escolheu entre os itens de UI.
- Backup e restauração via SAF, do BoomListener (2026-11-20): o mantenedor não o escolheu entre os itens de estrutura.
- Estrutura multimódulo do Gradle com `build-logic` (2026-11-20): não adotada; peso demais para um app deste tamanho.

- Download paralelo por arquivo e aria2 (2026-11-24): o registro de velocidade mostrou 106 de 111 downloads em áudio de uma parte só, e o tempo pesado está na conversão e na junção, não no download. Só interessa melhorar a conversão.
- Chip "Colar o que foi copiado" na Home (2026-11-24): redundante, o campo já tem o botão de colar.
- Carrossel que move título e pílulas junto com a lista (2026-11-24): só o conteúdo se move; as pílulas só animam o destaque.

## Limitações desta sessão
- A rede da sessão bloqueia `services.gradle.org`: nada que baixe o Gradle roda aqui (o wrapper só foi provado pelo CI).
- Sem acesso às dependências, a sessão não compila: o CI é a única prova. Nada novo foi testado no aparelho pela IA.

## Contexto atual
- HTTP 403 (2026-12-25, registro do mantenedor, 4 casos): o 403 vem no primeiro pedido (bytes 0–10485759), corpo vazio, sem dica; os endereços são do cliente `c=VISIONOS`, sem `pot`, com `expire` a ~6 h, então nem expiração nem PO Token explicam (os endereços que funcionam também não têm `pot`). A releitura resolveu 3 de 4; no 4º a releitura veio com outro servidor (`fvip=5`, `mn=sn-gpv7ynel`) que também deu 403, e um novo download reusou esse endereço guardado até uma nova leitura funcionar (corrigido: `MediaRepository.forget` na segunda falha). Causa em aberto: hipótese de servidor de borda que recusa, não provada. Registro temporário continua. Hipótese testada a seguir: o app baixava com User-Agent de Firefox, enquanto o extrator busca esses endereços com o do cliente que os gerou (o VISIONOS não usa PO Token no extrator v0.26.5, lido no código).
- Vídeo com restrição de idade (2026-12-27, provado pelo registro do mantenedor: `AgeRestrictedContentException`, link `youtu.be/4pY3hlQEOc0`): o app não tem login, então não lê esses vídeos; a sheet mostra mensagem própria (`FailReason.AGE_RESTRICTED`, `download_error_age_restricted`). Login com a conta do usuário foi oferecido e fica adiado: feature grande, com dados sensíveis e chamadas novas ao Google; só com autorização do mantenedor. Só compilado pelo CI; não provado no aparelho.
- Registro de falhas (2026-12-27): o registro da ferramenta abaixo também anota o motivo exato de cada link que não pôde ser lido (`MediaRepository.failureSink` ligado em `IntruphonApp`, `data/stats/FailureText`, teste `FailureTextTest`; etapa "link read"), porque a sheet mostra uma mensagem só para tudo que não é rede. Motivo: o mantenedor tentou baixar um vídeo do YouTube que a sheet recusou de cara; causa desconhecida até o registro. Sai junto com a ferramenta.
- Terceira ferramenta temporária (2026-12-11): registro dos HTTP 403 de download (`data/stats/HttpLog`, `data/net/StreamUrlInfo`, `HttpFileDownloader.failureDetail`, `DownloadEngine.downloadWithRetry`, Ajustes → Sistema, strings `settings_http_*`, testes `HttpLogTest` e `StreamUrlInfoTest`). Mostra status, cabeçalhos e corpo da resposta, posição no arquivo, parâmetros do endereço (sem valores secretos) e a segunda tentativa. Hipótese em aberto: PO Token exigido pelo cliente do link; só o registro decide. Sai por inteiro antes do release público (o retry de 403 em si é feature e fica; só o registro sai).
- Segunda ferramenta temporária (2026-12-08): registro do que o Spotify devolve (resposta do oEmbed e relatório da página de embed) (`data/stats/SpotifyLog`, Ajustes → Sistema, strings `settings_spotify_*`, teste `SpotifyLogTest`, uso em `SpotifyLinks`). Sai por inteiro antes do release público, junto com a de baixo.
- Ferramenta temporária no código (2026-12-04): registro de tempo da leitura do link (`data/stats/LoadLog`, Ajustes → Sistema, linhas marcadas TEMPORARY em `ShareActivity`, `MediaRepository`, `DownloadSheet`, `SystemSettings` e nas strings `settings_load_*`). Serve para achar por que a sheet "Lendo o link…" demora; sai por inteiro antes do release público.
- Foco: v0.1.0 publicada (Release no GitHub). Próximos: novas fontes além do YouTube. Cores: o app usa as próprias, tiradas do ícone; "Usar cores do sistema" (Android 12+) vem desligado por padrão.
- Problemas conhecidos: Ajustes em categorias, painel recolhível, `AppSheet`, `Selection`, caches por KB e o quadro puro do ícone só compilados pelo CI; testado no aparelho só com YouTube (áudio M4A/MP3, vídeo 1080p, tags, capa, biblioteca); a interface nova vem sendo vistoriada pelo mantenedor no aparelho a cada build (o que ele não comentou, a IA não dá como testado); exclusão pelo sistema, Sobre e aviso de atualização só compilados pelo CI; a v0.1.0 é a última Release pública, então o aviso de atualização ainda não teve versão nova para mostrar; a conversão MP3 em Java pode ser lenta em músicas longas.
