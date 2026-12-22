# ArrHub

<p align="center">
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Versão" src="https://img.shields.io/badge/versão-1.6.7-blue">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.2-7F52FF?logo=kotlin&logoColor=white">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white">
  <img alt="Licença MIT" src="https://img.shields.io/badge/licença-MIT-green">
  <img alt="Desenvolvido com IA" src="https://img.shields.io/badge/desenvolvido%20com-IA-orange">
</p>

App Android para gerir, num só sítio, o **Seerr**, o **Radarr**, o **Sonarr**, o **qBittorrent** e os ficheiros do servidor através do **File Browser**.

> **Desenvolvido com IA.** O código desta app foi escrito com um assistente de IA (Claude, da Anthropic). Usa-a por tua conta e risco.

## Capturas de ecrã

<p align="center">
  <img src="docs/screenshots/tablet-seerr.png" width="820" alt="Seerr num tablet">
</p>

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/seerr-descobrir.png" width="200" alt="Seerr: Descobrir"><br><sub>Seerr: Descobrir</sub></td>
    <td align="center"><img src="docs/screenshots/seerr-generos.png" width="200" alt="Seerr: géneros e estúdios"><br><sub>Seerr: géneros e estúdios</sub></td>
    <td align="center"><img src="docs/screenshots/seerr-detalhe.png" width="200" alt="Seerr: detalhe de uma série"><br><sub>Seerr: detalhe de uma série</sub></td>
    <td align="center"><img src="docs/screenshots/seerr-pedidos.png" width="200" alt="Seerr: pedidos"><br><sub>Seerr: pedidos</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/radarr-biblioteca.png" width="200" alt="Radarr: biblioteca"><br><sub>Radarr: biblioteca</sub></td>
    <td align="center"><img src="docs/screenshots/radarr-filme.png" width="200" alt="Radarr: detalhe de um filme"><br><sub>Radarr: detalhe de um filme</sub></td>
    <td align="center"><img src="docs/screenshots/radarr-pesquisa-interativa.png" width="200" alt="Radarr: pesquisa interativa"><br><sub>Radarr: pesquisa interativa</sub></td>
    <td align="center"><img src="docs/screenshots/sonarr-serie.png" width="200" alt="Sonarr: temporadas e episódios"><br><sub>Sonarr: temporadas e episódios</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/qbittorrent.png" width="200" alt="qBittorrent"><br><sub>qBittorrent</sub></td>
    <td align="center"><img src="docs/screenshots/ficheiros.png" width="200" alt="Ficheiros"><br><sub>Ficheiros</sub></td>
    <td align="center"><img src="docs/screenshots/menu.png" width="200" alt="Menu lateral"><br><sub>Menu lateral</sub></td>
    <td align="center"><img src="docs/screenshots/seerr-claro.png" width="200" alt="Tema claro"><br><sub>Tema claro</sub></td>
  </tr>
</table>

Os filmes, as séries, as capas e os endereços são inventados.

## Requisitos

- **Android 8.0 ou superior** (`minSdk 26`, `targetSdk 36`), em telemóveis e tablets.
- Os serviços que quiseres usar, acessíveis a partir do telemóvel (rede local, VPN ou domínio público):
  - Seerr, Overseerr ou Jellyseerr;
  - Radarr v3+ e Sonarr v3+/v4;
  - qBittorrent 4.x ou 5.x;
  - File Browser.

## Instalação

Descarrega o `ArrHub-1.6.7.apk` da página [Releases](https://github.com/ToshGate/ArrHub/releases) e instala-o.

O APK é assinado com o certificado `CN=ToshGate` (SHA-256 `58:97:DE:E9:…:B7:03`). As versões até à 1.6.2 usavam outra chave: se tens uma delas instalada, desinstala-a primeiro. Desinstalar apaga as definições da app.

## Funcionalidades

- **Menu lateral:** Seerr, Radarr, Sonarr, qBittorrent, Ficheiros e Definições. No telemóvel é uma gaveta. Em tablets e em landscape (≥ 600 dp) fica fixo e pode encolher para uma barra de ícones.
- **Arranque:** a app abre sempre no Seerr. Se o Seerr não estiver configurado, abre o primeiro serviço configurado.
- **Visual:** tema escuro ou claro (segue o sistema ou fica fixo), com uma cor de destaque por serviço.
- **Sessão persistente:** as API keys, as palavras-passe e o cookie do qBittorrent ficam cifrados (AES-256-GCM com o Android Keystore). Depois de guardados, os segredos nunca voltam a ser mostrados, só podem ser substituídos.

### Seerr

Funciona com Seerr, Overseerr e Jellyseerr, que usam a mesma API (`/api/v1`, header `X-Api-Key`).

- **Separadores:** Descobrir, Filmes, Séries e Pedidos.
- **Descobrir:**
  - pesquisa, tendências, filmes populares, "Brevemente nos cinemas", séries populares e novas séries em breve;
  - géneros de filmes e de séries, estúdios e canais/plataformas;
  - "Ver mais" e "Ver todos" abrem listas completas, com mais páginas ao deslizar.
- **Filmes / Séries:**
  - o catálogo do TMDB, com as ordenações do Seerr: popularidade, data de estreia, classificação TMDB e título, crescente ou decrescente;
  - a ordenação escolhida fica guardada;
  - ao ordenar por classificação, só entram títulos com pelo menos 100 votos.
- **Pedidos:**
  - filtros (pendentes, aprovados, em falta, disponíveis…);
  - aprovar, recusar e apagar.
- **Detalhe:**
  - estado, sinopse e realização/argumento ou criação;
  - elenco com fotografias e personagens;
  - pedidos existentes;
  - pedir um filme ou escolher as temporadas de uma série.
- **Ao pedir:**
  - escolhes o servidor (se houver mais de um), o perfil de qualidade e a pasta raiz, lidos do Seerr;
  - as tuas predefinições ficam nas Definições do Seerr (ícone ⚙ no separador), separadas para filmes e séries.
- **Estados:**
  - "Aprovado" a vermelho: aprovado, mas ainda sem ficheiro nem download;
  - "A descarregar X%": está na fila do Radarr/Sonarr;
  - verde: disponível, total ou parcialmente.

### Radarr / Sonarr

- **Biblioteca:**
  - grelha de capas com pesquisa;
  - filtros: todos, monitorizados, não monitorizados, descarregados, em falta;
  - tamanho das capas configurável.
- **Detalhe:**
  - pesquisar, monitorizar e eliminar;
  - no Sonarr, temporadas e episódios, com a mais recente em cima.
- **Pesquisa interativa:**
  - releases de todos os indexers, para um filme, temporada ou episódio;
  - ordenar, filtrar e forçar o download.
- **Fila e calendário:**
  - downloads em curso, com remover e blocklist;
  - lançamentos próximos.
- **Adicionar:** perfil de qualidade, pasta raiz e "pesquisar agora", com predefinições por serviço.
- **Definições do servidor:**
  - indexers, clientes de download, listas, notificações e metadados, com formulários gerados a partir do schema do servidor;
  - sistema: estado, saúde, disco, tarefas, backups, logs e reiniciar.

### qBittorrent

- **Lista:**
  - torrents em tempo real, com as velocidades globais;
  - filtros por estado e por categoria.
- **Ações:**
  - pausar ou retomar, verificar, reanunciar e eliminar, com ou sem ficheiros;
  - mudar a categoria.
- **Adicionar:** magnet ou URL, com categoria. A app abre links `magnet:` vindos de outras apps.
- **Versões:** suporta qBittorrent 4.x e 5.x e deteta a versão automaticamente.

### Ficheiros (File Browser)

Integrado a partir do projeto [File Browser on Android](https://github.com/ToshGate/Filebrowser-on-Android) (MIT), sem a autenticação própria dessa app. O servidor configura-se nas Definições do ArrHub.

- **Navegação:** pastas, ordenação e miniaturas.
- **Transferências:**
  - uploads de ficheiros e pastas (TUS), com pausa e retoma;
  - downloads de ficheiros, de pastas e de pastas em ZIP, em segundo plano e com notificação.
- **Gestão:** copiar, mover, mudar o nome e apagar.

## Autenticação

| Serviço | Método |
|---|---|
| Seerr / Overseerr / Jellyseerr | Header `X-Api-Key`. O "Testar" valida a chave em `/api/v1/auth/me` |
| Radarr / Sonarr | Header `X-Api-Key`, com `?apikey=` se receber 401 |
| qBittorrent ≥ 5.2 | API key (`Authorization: Bearer …`) ou utilizador/palavra-passe |
| qBittorrent < 5.2 | Utilizador/palavra-passe e cookie de sessão; volta a entrar sozinha quando a sessão expira |
| File Browser | Utilizador/palavra-passe e token JWT no header `X-Auth` |
| Reverse proxy | Autenticação básica por serviço, ou um **login do proxy partilhado** para todos. O login próprio de cada serviço tem prioridade |

## Notas de rede

- Usa **HTTPS** sempre que os serviços estiverem expostos na internet.
- HTTP em claro está permitido em `res/xml/network_security_config.xml`, para acesso por IP na rede local.
- Certificados self-signed: instala a CA no Android. A app confia nas CAs do utilizador.
- URL com sub-caminho (reverse proxy) é suportado, por exemplo `https://exemplo.pt/radarr`.
- As mensagens de erro indicam o endereço com a porta e, quando existe, a resposta do próprio serviço.
- As capas do Seerr vêm diretamente do TMDB (`image.tmdb.org`).

## Limitações

- Os pedidos do Seerr não têm opção de 4K.
- As ordenações dos separadores Filmes e Séries só se aplicam aos catálogos gerais. As listas "Ver mais", de género, estúdio e canal ficam pela ordem do Seerr.
- O estado "A descarregar" depende da sincronização do Seerr com o Radarr/Sonarr, que acontece de poucos em poucos minutos.
- Os campos OAuth e captcha das definições do servidor só podem ser configurados na interface web.

## Estrutura

```
app/src/main/java/com/arrhub/app/
├── ArrHubApp.kt / MainActivity.kt
├── di/AppContainer.kt          DI manual
├── data/
│   ├── settings/               DataStore cifrado, Keystore, cookies
│   ├── network/                Interceptors, ApiProvider, mensagens de erro
│   ├── arr/  manage/           Radarr/Sonarr: APIs, repositórios, definições do servidor
│   ├── seerr/                  Seerr: API, modelos, repositório
│   ├── qbit/                   qBittorrent
│   └── artwork/                Cache de imagens
├── files/                      File Browser (navegação, uploads, downloads)
└── ui/
    ├── navigation/AppShell.kt  Menu lateral e navegação
    ├── seerr/  arr/  manage/  qbit/  settings/
    └── common/  theme/
```

## Compilar

1. Abre a pasta no Android Studio (com suporte para AGP 8.13 e SDK 36), ou usa `./gradlew assembleRelease`.
2. Para assinar a release, cria um `keystore.properties` na raiz:
   ```properties
   storeFile=a-tua-chave.jks
   storePassword=…
   keyAlias=…
   keyPassword=…
   ```
   O `storeFile` é relativo à raiz do projeto. A chave e o `keystore.properties` estão no `.gitignore`. Sem eles, a release sai por assinar.

## Licença

[MIT](LICENSE) © 2026 ToshGate
