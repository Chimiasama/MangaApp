# Downloads em segundo plano

O acompanhamento fica em **Biblioteca → Downloads**. A tela da obra tem resumo
de concluídos/total e o botão **Acompanhar downloads**, que abre essa aba. O ícone
Biblioteca indica pedidos pendentes; se só houver falhas, mostra `!`.

## Problemas encontrados

O lote anterior só criava DownloadEntity quando ChapterDownloadManager começava a
transferir páginas. Fila, espera por conexão, obtenção de URLs e preparação de PDF
não apareciam no app. Falhas nessa preparação podiam terminar no WorkManager sem
registro na lista. A biblioteca também chamava qualquer estado não concluído de
“Baixando”, incluindo falhas.

ChapterDownloadWorker construía MangaRepository sem appContext; a fonte MangaDash
ficava sem cacheDir e não conseguia preparar PDFs. O caminho individual criado
pela Activity fornecia esse contexto, explicando a diferença observada.

## Comportamento corrigido

- Os registros QUEUED são persistidos antes do agendamento; PREPARING identifica
  obtenção/conversão das páginas, DOWNLOADING contém contadores reais de páginas,
  RETRYING aguarda nova tentativa e FAILED permanece visível com opção de repetir.
- A preparação do worker usa o contexto da aplicação, incluindo cache do MangaDash.
  Resolução de páginas sem sucesso também atualiza o banco. Cancelamento cooperativo
  preserva espera; a saída inesperada de uma fase ativa registra falha.
- Lote e botão individual usam a mesma fila WorkManager. KEEP por capítulo evita
  substituir trabalho ativo; concluídos não são reenfileirados, e arquivos parciais
  válidos continuam sendo aproveitados pelo gerenciador existente.
- Até dois capítulos são preparados/transferidos por vez para limitar memória dos
  PDFs; os demais aguardam. O lote é persistente e respeita conectividade e a
  execução em segundo plano concedida pelo Android. A interface não promete início
  imediato: “Na fila” pode significar espera por execução ou conexão.
- Excluir cancela o trabalho único antes de remover arquivos/registro. Exclusão e
  adição de lotes são serializadas; callbacks tardios só atualizam registros
  existentes, sem recriar os excluídos.
- Downloads incompletos não abrem como leitura offline; preparação, falha e retry
  têm rótulos próprios. Ativos aparecem antes dos concluídos na lista.

Não houve alteração de esquema Room: os estados são strings na coluna existente.
Transporte MangaDex/HTTP3, fontes e validação das páginas baixadas permanecem iguais.

## Atualização de uma fila antiga

Trabalhos pendentes já persistidos usam o worker corrigido quando executados. Como
os lotes antigos não registravam todos os itens no banco do app, tocar novamente
em Baixar todos após atualizar recompõe a visibilidade da fila. Trabalhos ativos
com o mesmo capítulo são mantidos e os já concluídos são preservados. Trabalhos
antigos que já terminaram com falha precisam dessa nova solicitação.

## Verificação

DownloadQueueTest valida visibilidade antes do agendamento, deduplicação, preservação
de progresso/concluídos, falha de agendamento e contagens. ChapterDownloadWorkerTest
exercita o worker real com servidor local, preparação visível antes da resposta,
download de PDF, armazenamento e estados de retry/falha. O teste usa um shadow
somente para a ponte PdfRenderer nativa: Robolectric API 36 não implementa o método
Android FileDescriptor.getOwnerId$. O restante do helper, bitmaps, validação e Room
é real. PDFs públicos do MangaDash foram decodificados separadamente com Poppler
nos testes remotos, incluindo as 71 páginas do primeiro capítulo de Spy × Family.
Os testes de interface verificam o atalho da obra, abertura da aba Downloads,
estados visíveis e ação de repetir. A execução pelo agendador em aparelho físico
continua sendo uma verificação manual.

No celular: solicitar alguns capítulos ou o lote, conferir fila/preparação e total
na obra, abrir Acompanhar downloads, sair do app e retornar, repetir um capítulo
com falha, excluir um pendente e abrir um concluído sem conexão.

Validação final: assembleDebug e a suíte completa de 226 testes passaram.
Depois da proteção para excluir registros sem diretório de páginas, assembleDebug
foi repetido com os testes de fila e de integridade/retomada de capítulos locais,
também sem falhas. O caminho de conexão MangaDex validado anteriormente não mudou.

## Serviço de transferência — versão 1.2.0

Os workers agora entram em primeiro plano **antes** da resolução de páginas/PDFs e
antes de esperar uma das duas vagas de transferência. O serviço do WorkManager tem
tipo `dataSync`, as permissões correspondentes e notificações silenciosas por
capítulo, com fila, preparação e progresso real. O Android pode agrupá-las. Tocar na
notificação abre Biblioteca → Downloads, inclusive com o app já aberto.

No Android 13 ou mais recente, a permissão de notificações é solicitada ao iniciar
um download. Negá-la não bloqueia o trabalho: o acompanhamento continua na biblioteca
e o sistema pode mostrar a transferência na área de apps ativos em vez da gaveta.
A permissão não é solicitada na inicialização do aplicativo.

O enfileiramento de um lote e o cancelamento/exclusão usam um escopo da aplicação e
um mutex compartilhado. Destruir a tela/ViewModel que aguardava a operação não
interrompe o restante do lote nem libera uma exclusão no meio do enfileiramento.
A fila efetiva continua persistida no WorkManager e os arquivos no armazenamento do
app. Reabrir a interface não reinicia nem duplica downloads ativos.

Falhas temporárias de páginas também podem retornar `retry` ao WorkManager, até duas
novas tentativas, aproveitando arquivos já válidos. HTTP 403/429 e certificados
inválidos não provocam novas tentativas. A validação de imagem e o arquivo temporário
`.part` permanecem, para evitar capítulos incompletos apresentados como concluídos.

WorkManager foi atualizado para 2.12.0, compatível com o compileSdk existente e com
tratamento dos limites de tempo de serviços dos Androids recentes. O serviço não
burla limites do sistema: force-stop, restrições do fabricante e cotas de trabalho
podem interromper/adiar transferências. Voltar à home ou trocar de aplicativo não é
um pedido de cancelamento. O progresso e a fila sobrevivem às interrupções geridas
pelo WorkManager; o comportamento de firmware Samsung não é reproduzido por testes
Robolectric.

Verificação manual: iniciar um capítulo e um lote, voltar para Explorar, abrir outro
app e apagar a tela por alguns minutos; conferir a notificação e o aumento de páginas
em Biblioteca → Downloads. Tocar na notificação com o app aberto/fechado deve abrir a
fila. Negar notificações deve manter os downloads; excluir um capítulo deve cancelar
somente esse pedido. Depois de uma queda real de rede, conferir retomada e integridade
das páginas baixadas.

Validação da 1.2.0: APK compilado e Android Lint sem erros. Os testes de downloads,
notificação, navegação fria/aberta, fila e reparação de páginas foram executados
com sucesso. O teste novo de cancelamento do chamador confirma que o lote segue
no escopo da aplicação. A promoção para `dataSync` ocorre antes da preparação do PDF.
Os testes usam Robolectric e respostas locais, sem teste físico de tela apagada.
