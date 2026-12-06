# Favoritos, exclusão em lote e verificação MangaDash (1.3.0)

## Novos capítulos dos favoritos

- WorkManager periódico único, padrão 12 horas, opções 6/12/24 horas e desativado em Ajustes → Atualizações dos favoritos.
- Consulta adicional ao abrir o app (ou adicionar favorito), com limite de uma tentativa por obra/idioma por hora.
- Internet conectada e bateria não baixa obrigatórias. Sem serviço permanente/foreground, capas, páginas ou downloads automáticos. O Android pode adiar a execução.
- As fontes são as mesmas do catálogo, incluindo regras personalizadas, e a consulta usa a fonte da obra e o idioma escolhido nas preferências. Não pesquisa por título em outras fontes.
- Snapshot persistido em DataStore separado, incluindo IDs conhecidos, pendentes e horário da última tentativa. Primeira resposta não vazia cria a referência; não avisa sobre todo o acervo antigo. Listas vazias, falhas e catálogos temporariamente menores não apagam os IDs conhecidos.
- Cada consulta é limitada a 40 segundos, a rodada a 8 minutos. Consultas sequenciais; falhas aguardam a próxima oportunidade sem ciclo de retentativas.
- Novos IDs geram notificação por obra e indicação em Biblioteca → Favoritos. A permissão de notificação é solicitada ao favoritar/ativar o recurso; sem permissão, a indicação dentro do app continua disponível.
- Abrir a lista de capítulos reconhece os IDs pendentes efetivamente presentes na lista. Remover dos favoritos remove o acompanhamento e a notificação.

## Exclusão de downloads

Biblioteca → Downloads → Selecionar permite selecionar todos, selecionar todos de uma obra ou escolher “Selecionar intervalo” dentro de uma obra e tocar nos dois extremos (em qualquer ordem). O intervalo inclui os extremos e segue a ordem exibida, inclusive capítulos decimais/especiais entre eles. A confirmação mostra a quantidade antes de excluir.

A operação deduplica IDs, cancela o trabalho de cada capítulo e espera a seção crítica do worker antes de excluir arquivos e registro. Usa a fila de operações do aplicativo, independente da tela. Uma falha de arquivo não impede excluir os demais; o registro com falha permanece para nova tentativa. Favoritos, progresso e marcadores são preservados.

## MangaDash

Em 2026-12-06, o catálogo e os capítulos de The Apothecary Diaries responderam em mangadash.net, mas o capítulo inicial retornou HTML com `#chapter-turnstile-form`, “Verificação de segurança” e Cloudflare Turnstile, sem `chapterViewerData` nem PDF. Isso é uma exigência de verificação, não evidência de ausência do capítulo. O redirecionamento para apostas relatado no Chrome não foi reproduzido como redirecionamento HTTP do leitor nativo.

O app identifica esse estado e oferece “Verificar acesso” no erro do leitor. Uma Activity não exportada abre a página real em WebView para a pessoa concluir o desafio. Ao voltar, o leitor tenta de novo, usando os cookies da sessão legítima e a identificação real desse WebView somente nos hosts MangaDash conhecidos. O interceptor de rede aplica os cookies por requisição, inclusive redirecionamentos, sem enviá-los a outros hosts. As sessões ficam fora do backup.

Navegação externa, janelas e recursos de anúncios fora da lista de hosts permitidos são bloqueados nessa tela. JavaScript/DOM são habilitados apenas para a verificação; acesso a arquivos e conteúdo misto ficam desabilitados. Não há solver, cookies inventados, alteração de DNS, certificados ignorados ou promessa de que o site aceitará todo WebView/TLS. A aceitação do desafio e a retomada real exigem validação humana no celular. Se o site renovar ou rejeitar a sessão, será necessário verificar novamente; os downloads não insistem automaticamente em desafios.

## Validação

Testes determinísticos: referência inicial, atualizações sem avisos duplicados, persistência, erro/vazio, remoção durante consulta, frequência/bateria, notificação e navegação, intervalo inclusivo, confirmação de exclusão, falha parcial, reconhecimento do HTML Turnstile e isolamento de sessão.

Auditoria remota opt-in, sem depender de uptime no CI normal:

```sh
./gradlew :app:testDebugUnitTest -PliveSources=true --tests com.example.LiveSourceHealthCheck
```

No celular: conceder notificações, favoritar uma obra e aguardar uma atualização real após criar a referência; ajustar/desativar a frequência; negar notificações e conferir o aviso interno; selecionar capítulos 100 e 80, cancelar a confirmação e depois excluir; excluir download ativo; verificar se outros downloads seguem; abrir The Apothecary Diaries/MangaDash, concluir a verificação e conferir a volta ao leitor e o download.

### Resultado da auditoria de 2026-12-06

| Fonte / obra de amostra | Busca e capítulos | Imagens e leitura |
| --- | --- | --- |
| MangaDex / Dragon Ball (pt-BR) | 25 resultados; 164 capítulos | Capa e página 1 decodificadas; capítulo com 31 páginas |
| Mangaflix / Dragon Ball (pt-BR) | 30 resultados; 524 capítulos | Capa e página 1 decodificadas; capítulo com 35 páginas |
| WeebCentral / Dragon Ball (en) | 9 resultados; 520 capítulos | Capa e página 1 decodificadas; capítulo com 36 páginas |
| LeerCapítulo / Dragon Ball Full Color (es) | 3 resultados; 520 capítulos | Capa e página 1 decodificadas; capítulo com 33 páginas |
| MangaDash / The Apothecary Diaries (pt-BR) | 1 resultado; 128 capítulos | Capítulo exige verificação humana; capa externa da AniList respondeu HTTP 403 neste ambiente, inclusive com Referer |

Os quatro fluxos de leitura acessíveis passaram. A auditoria remota manteve uma falha explícita na imagem da MangaDash, em vez de considerar a capa bloqueada como sucesso ou parar antes de verificar os capítulos. Isso não prova que a AniList esteja bloqueada na rede do celular. Não houve solução automática do Turnstile; a aceitação da sessão exige o teste humano no aparelho.

A suíte determinística de 276 testes passou sem falhas antes da auditoria. A auditoria também verificou que o interceptor da sessão MangaDash deve preservar a identificação das outras APIs; há cobertura específica para essa separação e para não transmitir cookies em redirecionamentos externos.
