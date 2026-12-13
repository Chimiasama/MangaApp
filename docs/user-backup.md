# Backup de leitura e remoção das estatísticas — 1.4.0

## Como usar

1. Em Ajustes → Backup e restauração, toque em **Salvar backup**.
2. Escolha um local que sobreviva à desinstalação, como Downloads ou um provedor de arquivos/nuvem disponível no seletor do Android.
3. Na instalação nova, entre na mesma área e toque em **Restaurar backup**.
4. Escolha o arquivo `.json`, confira a prévia e confirme a restauração.

O arquivo guarda favoritos, metadados das obras necessárias ao histórico, capítulos conhecidos, última página e rolagem, posição proporcional/zoom do leitor, capítulos marcados como lidos, marcadores manuais/automáticos, histórico de buscas e configurações portáveis (inclusive idioma, fontes personalizadas e seções da tela inicial).

Os arquivos dos capítulos baixados continuam na exportação ZIP da Biblioteca. O backup de dados não cria registros de download fictícios nem depende de caminhos privados da instalação anterior. Sessões/cookies, modo debug e permissões/pasta de exportação do Android não são transportados; a pasta ZIP pode ser escolhida novamente no novo aparelho.

## Regras da restauração

- A importação combina dados; não apaga os favoritos, downloads ou leituras já existentes.
- Favoritos e capítulos lidos são unidos. A posição de leitura com o horário mais recente prevalece.
- Marcadores são identificados por obra/capítulo/página, não pelos IDs numéricos do banco anterior. Marcadores automáticos têm uma entrada por obra; entradas antigas duplicadas são consolidadas na exportação.
- Uma prévia e confirmação aparecem antes de qualquer alteração. Cancelar a seleção ou a prévia não modifica dados.
- As configurações portáveis presentes no arquivo são aplicadas. URIs de permissões antigas e sessões de navegador ficam fora da lista de campos permitidos.
- Uma posição/viewport antiga da instalação atual não pode substituir o progresso importado. Se o arquivo não tiver viewport compatível, a retomada usa página e rolagem do histórico.
- Operações da biblioteca usam transação Room. Se a importação falhar, as alterações do banco são revertidas; há compensação da edição correspondente das preferências.
- Abrir/salvar o backup não altera o horário de uma leitura cuja posição já estava salva. O estado pendente do leitor é gravado antes da captura e invalidado antes da importação para evitar sobrescrever o progresso restaurado.

## Formato e validação

JSON UTF-8 identificado por `format: manga-reader-user-backup`, `version: 1`, data e versão do app. Limite de 25 MB e 200 mil registros. O arquivo é validado antes da restauração: versão, campos obrigatórios, páginas, configurações permitidas e IDs duplicados/inválidos. Versões futuras e arquivos incompletos são recusados com mensagem, sem importação parcial. Não é uma cópia binária do SQLite, portanto os IDs locais de marcadores/buscas podem ser recriados.

## Estatísticas

A aba, a tela, o modelo de apresentação e o cálculo de estatísticas de leitura foram removidos. Favoritos, marcadores, histórico e downloads continuam na Biblioteca. A tabela antiga de sessões permanece apenas por compatibilidade com o esquema existente; não é consultada pelo módulo removido nem incluída no backup. Não há migração destrutiva do histórico.

## Verificação

Os testes verificam arquivo real pelo ContentResolver, captura/restauração em banco vazio, preferências/viewport, progresso mais recente, importação repetida, marcadores com IDs conflitantes, dados incompletos, registros duplicados, limite do arquivo, caminhos inválidos e rollback de uma importação conflitante. A tela exige confirmação, permite cancelar a prévia e não expõe mais a aba de estatísticas. O teste do ViewModel reabre o leitor na página importada e verifica que o estado anterior não a sobrescreve.

No celular, conferir: salvar em Downloads, escolher o mesmo arquivo na restauração, cancelar a prévia, confirmar a importação, abrir uma obra do histórico na página correta e conferir favoritos/marcadores. Para testar numa instalação nova, primeiro guarde o arquivo fora da pasta do app. Os PDFs/imagens offline devem ser exportados separadamente se também precisar deles.
