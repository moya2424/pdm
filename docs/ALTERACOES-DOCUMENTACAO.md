# Registo de alterações — documentação (11/12/2026)

## O que mudou

| Ficheiro | Alteração |
|---|---|
| `docs/RELATORIO.md` | Reescrito como relatório final do trabalho prático, com a estrutura pedida no enunciado (capa, índice, matriz de requisitos 21+4 e 6, arquitetura, 7 serviços com modelos e endpoints, MVVM por módulo, Room e outbox, UI/hardware/permissões, testes e execução, limitações). |
| `docs/Relatorio-TrailLink-PDM.pdf` | Regenerado a partir do `RELATORIO.md`: capa, índice com números de página, cabeçalhos e rodapés com paginação, diagramas vetoriais. |
| `docs/img/*.svg` (novo) | Seis diagramas usados no relatório: `arquitetura`, `mvvm`, `modelo-room`, `sincronizacao`, `gps`, `navegacao`. |

As versões anteriores de `RELATORIO.md` e do PDF continuam no histórico git (commit `d1fa7b7`).
Nenhum ficheiro de código (`app/`, `backend/`) foi alterado.

## Porquê

- O relatório anterior não cobria todos os pontos pedidos (tabelas completas de endpoints com
  erros, matriz dos requisitos opcionais, permissões em runtime, verificação do backend).
- Cada afirmação foi confirmada contra o código atual; foram retiradas afirmações que já não
  correspondiam ao código e acrescentadas limitações reais encontradas na revisão.
- Os diagramas ficam em SVG separados para serem renderizados tanto no GitHub (via
  `RELATORIO.md`) como no PDF, sem perda de qualidade.

## Como foi verificado

- Backend: os sete serviços foram arrancados com Node.js e testados através do gateway
  (resultados na secção 7.2 do relatório).
- PDF: todas as páginas foram convertidas em imagem (`pdftoppm`) e revistas para detetar texto
  cortado, tabelas partidas ou diagramas sobrepostos.

## Atualização após o merge com `origin/main` (PR #1)

O PR #1 passou a definir `DATA_FILE=/data/db.json` no Compose, a enviar eventos `like`/`unlike` e
`previousStars` ao `stats` e alinhou as estatísticas semente. O relatório foi atualizado para
refletir essas alterações (secções 2.2, 2.3, 3.1, 3.6, 3.9, 7.2 e 8), e a verificação do backend
foi repetida sobre a versão de `main`.

## Pontos que continuam em aberto (não alterados)

1. Não há `healthcheck` no Compose.
2. A suite `./gradlew testDebugUnitTest lintDebug` não foi executada nesta revisão (requer o
   Android SDK 37); o relatório lista os 55 testes a partir do código.
