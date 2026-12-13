# Prévia da sinopse em português

Segure a capa em Explorar, Pesquisar, Biblioteca ou nas sugestões para abrir a sinopse em um balão. O toque curto continua abrindo a obra; o coração continua alterando favoritos. Feche o balão pelo botão, tocando fora ou usando Voltar.

Uma descrição já em português da própria fonte é preservada e pode aparecer sem consultar o MyAnimeList ou baixar o tradutor. Para as demais sinopses, a consulta reaproveita o Jikan (MyAnimeList). O vínculo MAL informado pela MangaDex tem prioridade; sem vínculo, compara títulos e nomes alternativos, tipo e ano para evitar confundir adaptações. Se não houver correspondência segura ou o serviço falhar, tenta a descrição da própria fonte e identifica essa origem no rodapé. Nenhuma chamada adicional é feita durante a composição dos cards.

O Google Tradutor, por meio do ML Kit, identifica o idioma e traduz apenas de inglês para português. O download não ocorre ao abrir uma sinopse. Em Ajustes → Tradução ou no balão de uma sinopse em inglês, toque em **Baixar tradutor** para preparar o modelo (cerca de 30 MB). A tela distingue verificação, modelo ausente, espera por conexão, download em andamento, pronto e falha com nova tentativa. O SDK não informa bytes/porcentagem: o indicador é indeterminado, sem progresso inventado. O WorkManager mantém o download independente da tela; fechar o balão ou trocar de aba não o cancela. A confirmação de prontidão consulta o modelo realmente salvo, inclusive ao reabrir o app, sem depender de uma preferência ou backup. Depois, a tradução funciona no aparelho, sem nova transferência do modelo. Outras línguas não provocam downloads adicionais. Não requer chave de API ou conta paga. A atribuição oficial do Google acompanha as traduções; toque nela para ver o aviso sobre tradução automática. Serviço: https://cloud.google.com/translate. Termos ML Kit: https://developers.google.com/ml-kit/language/translation/translation-terms. O selo foi obtido, sem modificações, do pacote oficial https://docs.cloud.google.com/static/translate/images/google-translate-attribution.zip. O idioma escolhido para os capítulos não muda o idioma das sinopses. Se não conseguir traduzir, mostra uma mensagem em português com nova tentativa, sem exibir o original estrangeiro.

As sinopses prontas ficam em cache privado por 30 dias, com limite de 200 entradas. A tela de detalhes usa o mesmo serviço e cache; o carregamento não bloqueia os capítulos. A tradução automática pode conter imprecisões. Obras sem sinopse disponível apresentam o estado de indisponibilidade.

## Validação manual

- Em Explorar e Pesquisar, segurar uma capa e confirmar balão, título, texto em português e origem. Conferir Diários de uma Apotecária e Dragon Ball.
- Tocar normalmente na capa; tocar no coração; conferir que não abrem a prévia por engano.
- Sem o modelo, abrir uma sinopse em inglês: deve mostrar **Baixar tradutor**, sem iniciar download sozinho. Tocar no botão, sair da tela e voltar: conferir o estado. Também testar Ajustes → Tradução.
- Aguardar **Tradutor pronto para usar sem internet**, tocar em Tentar novamente na sinopse e conferir a tradução. Fechar/reabrir o app e confirmar que continua pronto.
- Com uma sinopse já em português, conferir que não exige o modelo.
- Sem conexão, agendar o download e conferir o estado de espera; reconectar e aguardar. Em falha, conferir nova tentativa.
- Reabrir uma prévia já traduzida sem conexão para confirmar o cache.
- Trocar o idioma de capítulos para inglês/italiano e confirmar que a sinopse continua em português.
- Abrir uma sinopse longa em retrato e paisagem, rolar o texto e fechar pelo botão, por fora e com Voltar.
- Sem conexão e sem cache, conferir mensagem e botão Tentar novamente; reconectar e repetir.
- Verificar sinopse na tela de detalhes e confirmar que capítulos e leitor continuam funcionando durante a preparação.

Os testes automatizados usam APIs e tradutor controlados. Download e qualidade real dos modelos ML Kit precisam ser conferidos no celular.
