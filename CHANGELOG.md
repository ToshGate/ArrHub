# Changelog

Todas as alterações relevantes do ArrHub. Datas no formato AAAA-MM-DD.

## [1.6.7] - 2026-12-22

Primeira versão publicada no GitHub. Junta as alterações desde a 1.0.

### Adicionado
- **Seerr** (também Overseerr e Jellyseerr), no topo do menu, com os separadores Descobrir, Filmes, Séries e Pedidos:
  - géneros, estúdios e canais, mais "Ver mais" e "Ver todos";
  - ordenações nos separadores Filmes e Séries;
  - elenco e equipa no detalhe;
  - perfil de qualidade e pasta raiz ao pedir, com predefinições;
  - tamanho das capas configurável.
- **Ficheiros:** separador File Browser (navegação, uploads e downloads em segundo plano), configurado nas Definições da app.
- Filtro "Monitorizados" no Radarr e no Sonarr.
- Login do proxy partilhado: as mesmas credenciais de reverse proxy para todos os serviços.
- Definições completas do servidor Radarr/Sonarr: indexers, clientes, listas, notificações, metadados e sistema.
- Pesquisa interativa no Radarr e no Sonarr, e filtro por categoria no qBittorrent.
- Detalhe de séries no Sonarr, com temporadas e episódios.
- Predefinições de perfil e pasta raiz ao adicionar, e tamanho das capas.
- Tema claro, escuro ou do sistema.
- Cache de imagens com limpeza automática.

### Alterado
- Compatível com **Android 8.0 ou superior** (antes exigia Android 16). Instala em tablets.
- APK assinado com a chave do projeto (`CN=ToshGate`).
- A app abre sempre no Seerr. Ordem do menu: Seerr, Radarr, Sonarr, qBittorrent, Ficheiros e Definições.
- Visual redesenhado no estilo "media center".
- O "Testar" do Seerr valida a API key, e não só se o servidor responde.
- As mensagens de erro mostram a porta e a resposta do próprio serviço.
- Os exemplos de URL nas definições mudam conforme o serviço.

### Corrigido
- As palavras-passe e API keys guardadas podiam voltar a ser vistas; agora só podem ser substituídas.
- A barra lateral não destacava a secção nos ecrãs interiores (detalhe de série ou filme, definições do servidor).
- As listas do Seerr voltavam ao topo ao abrir um título ou ao trocar de separador.
- Crash ao pesquisar na biblioteca sem resultados.
- Autenticação do Radarr/Sonarr e do qBittorrent atrás de um reverse proxy com autenticação básica.
