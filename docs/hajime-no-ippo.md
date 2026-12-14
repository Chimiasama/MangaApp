# Hajime no Ippo — investigação da MangaDex em 14/12/2026

A edição principal é `f7888782-0727-49b0-95ec-a3530c70f83b` (1989). A consulta real de `Hajime no Ippo` em PT-BR pelo parser do app encontrou essa edição.

## Catálogo da fonte

- O feed PT-BR retornou 30 registros, todos com páginas hospedadas e sem `externalUrl`.
- São 24 capítulos distintos: 1488–1511. Os seis registros adicionais são versões duplicadas dos capítulos 1488–1492 e 1511. O filtro/deduplicação do app preservou os 24 números.
- O feed consultado não contém capítulos 1–1487 em português. Isso não é um corte de paginação do aplicativo: todos os 30 registros couberam na primeira página da API, com `total=30`.
- A edição `Hajime no Ippo (Fan Colored)`, ID `6baeaf3a-4e85-4d35-939f-199a0b33eac0`, declara inglês e retornou zero capítulos PT-BR na consulta direta.
- Em inglês, a edição principal retornou nove registros. Os capítulos 1, 2 e 3 são links para o K Manga, com zero páginas hospedadas na MangaDex; não são capítulos disponíveis para leitura nativa por esta fonte.

A API não explica por que os capítulos antigos estão ausentes. Esses resultados não comprovam uma remoção por direitos autorais.

## Leitura verificada

O teste optativo `LiveHajimeIppoCheck` usa `MangaDexSource`, os DTOs, o `MangaDexCallFactory`, os interceptadores/cabeçalhos do app e o registro de páginas de produção. O proxy é apenas infraestrutura do ambiente de teste, não uma configuração inserida no app.

Foram transferidas e decodificadas pelo `BitmapFactory` do Android em Robolectric:

- Capa da edição principal.
- Todas as 19 páginas do capítulo 1488, ID `27185e2a-9c66-49db-8a12-c9828c1e629e`.
- Todas as nove páginas do capítulo 1511, ID `b103a2c3-4340-4986-bbcb-0a56cb57947b`.

Resultado: 29 imagens válidas, teste aprovado. Na consulta, os manifestos apontaram para um nó `mangadex.network`. Pedidos avulsos sem os cabeçalhos do app retornaram 404; com os cabeçalhos legítimos já utilizados pelo cliente do app, o nó entregou as imagens. Por isso um teste HTTP sem o cliente/cabeçalhos corretos não deve ser tratado como prova de que as páginas foram removidas.

Não foi reproduzida uma falha de leitura nos dois capítulos hospedados testados. Para investigar uma falha no celular, ainda é necessário identificar edição, idioma, capítulo e mensagem de erro. O teste não executa a interface no aparelho do usuário nem confirma seu caminho de conexão/cache local. Não houve alteração de transporte, filtros ou lógica de leitura baseada em hipótese.

Para repetir: `./gradlew :app:testDebugUnitTest -PliveSources=true --tests com.example.LiveHajimeIppoCheck`. O teste acessa serviços reais e fica fora da suíte padrão; a disponibilidade e o catálogo podem mudar.
