# Revisão final — MS-AV-03

A leitura integral do enunciado e a revisão estática dos módulos, configurações e arquivos de container não identificaram divergências funcionais que exigissem mudança de código. [Enunciado oficial](https://github.com/esensato/ms-2026-02/blob/main/MS-AV-03-Microservi%C3%A7os-Kafka.md).

## Requisitos e evidências

| Requisito | Implementação revisada | Evidência disponível |
| --- | --- | --- |
| Quatro microsserviços | Módulos `config-server`, `ticket-service`, `technical-service` e `financial-service` no [POM raiz](../pom.xml) e no [Compose](../compose.yaml) | Quatro processos de aplicação iniciados na validação local da Fase 2 |
| Quatro endpoints da triagem | `ChamadosController` da triagem declara POST, GET de detalhe, GET de lista e GET de histórico | HTTP 201 e 200, com 400 e 404 nas entradas de erro testadas na Fase 1 |
| Três endpoints técnicos | `ChamadosController` técnico declara PUT, GET de detalhe e GET de lista em `/api/chamados/tecnico` | Teste automatizado e execução HTTP local na Fase 2 |
| Três endpoints financeiros | `ChamadosController` financeiro declara PUT, GET de detalhe e GET de lista em `/api/chamados/financeiro` | Teste automatizado e execução HTTP local na Fase 2 |
| Atributos, categorias e status da triagem | `Chamado`, `NovoChamado` e `Categoria` cobrem `id`, `nomeCliente`, `email`, `telefone`, `categoria`, `descricao`, `status` e `dataAbertura`. Categorias `TECNICO` e `FINANCEIRO`, status `ABERTO` e `FECHADO`, abertura em `ABERTO` | Revisão do modelo e POSTs das duas categorias |
| Atributos técnicos | `ChamadoTecnico` e `AtualizacaoChamado` cobrem `id`, `nomeCliente`, `descricao`, `tipoConexao`, `velocidadeContratada`, `velocidadeInformada`, `possuiSinal`, `enderecoInstalacao` e `necessitaVisita`. Conexões `FIBRA`, `RADIO` e `CABO` | Modelo revisado. Consumo inicial, PUT de todos os campos setoriais e GET de confirmação na Fase 2 |
| Atributos financeiros | `ChamadoFinanceiro` e `AtualizacaoChamado` cobrem `id`, `nomeCliente`, `descricao`, `numeroFatura`, `valorFatura`, `dataVencimento`, `dataPagamento` e `formaPagamento`. Formas `PIX`, `BOLETO` e `CARTAO` | Modelo revisado. Consumo inicial, PUT de todos os campos setoriais e GET de confirmação na Fase 2 |
| Histórico dos chamados | `Historico`, `HistoricoRepository` e `ChamadosService` persistem `ABERTURA` e `ENCAMINHAMENTO`, com data e tópico quando aplicável | Histórico consultado antes e depois da reinicialização na Fase 1 |
| Dois tópicos e contrato de mensagem | `kafka-init` cria `chamado-tecnico` e `chamado-financeiro`. `ChamadosService` escolhe pelo enum de categoria, publica com UUID como chave e serializa apenas `id`, `nomeCliente` e `descricao` | Mensagens lidas por consumidor de console na Fase 1, com UUIDs `428a1664-f287-4a46-a1f3-b59c63c2f818` e `da3b7d6e-0cb6-4489-9219-37507f524462` |
| Consumo assíncrono e roteamento exclusivo | Um `ChamadoConsumer` por setor, com tópico e grupo próprios. O POST aguarda o broker, e os setores persistem via listeners separados | Na Fase 2, `249743ce-8081-4750-aa82-4cb4a20848f9` chegou ao técnico e `5ec46387-d65d-434f-b534-4a1861dc38b0` ao financeiro. Ambos os GETs cruzados retornaram 404 |
| Independência do H2 e persistência | Arquivos `ticket`, `technical` e `financial`, URLs JDBC separadas e um volume por atendimento. A triagem persiste via JPA e os setores fazem inserção condicional por UUID, preservando dados na reentrega | Arquivos H2 distintos observados nas execuções locais, leitura após reinício na triagem e testes de reentrega nos dois setores |
| Configuração centralizada | Perfil `native` no Config Server e arquivos em [config-repo](../config-server/src/main/resources/config-repo) para portas, Kafka e H2. Importação obrigatória no perfil de execução dos três atendimentos | Respostas do Config Server e importação nos logs dos três serviços nas fases anteriores |

## Revisão da implantação

O [Dockerfile](../Dockerfile) usa build multiestágio, com Maven e JDK 21 no estágio de build, `mvn verify` por módulo, JRE 21 e `curl` no estágio final. O [Compose](../compose.yaml) define rede padrão do projeto, portas publicadas em loopback, endereços internos por nome de serviço, volumes separados e verificações de saúde. O inicializador de tópicos depende do broker saudável. Os atendimentos dependem do sucesso do inicializador e do Config Server saudável. O perfil `docker` usa `kafka:29092` e monta os H2 em `/data`.

Os ajustes de entrega concentram-se no README, neste relatório, no [Smoke-Test](../scripts/Smoke-Test.ps1) e nas regras de exclusão do Git e do contexto de build Docker.

## Resultado e homologação aprovada

| Etapa | Resultado |
| --- | --- |
| Fase 1 | `BUILD SUCCESS`, três testes aprovados e validação local da triagem, do Config Server, do H2 e da publicação real |
| Fase 2 | `BUILD SUCCESS`, dois testes novos aprovados e fluxo de ponta a ponta com quatro microsserviços e Kafka KRaft local |
| Fase 3 | Revisão estática dos requisitos, Dockerfile e Compose. No PowerShell 5.1, respostas HTTP simuladas confirmaram 20 verificações no fluxo de sucesso (código 0), reconsulta após 404 transitório e interrupção diante de serviço indisponível (código 1) |
| Homologação manual em 07/12/2026 | O usuário confirmou o build dos quatro microsserviços, a inicialização da pilha completa via Docker Compose, o Config Server e o Kafka operacionais e os consumidores associados aos respectivos tópicos. O Smoke-Test retornou código 0 contra os containers, que foram encerrados com sucesso. |

**Status final: aprovado.** As evidências incluem a validação local, a revisão estática e a homologação da pilha em containers. O usuário confirmou a publicação e a verificação do [repositório no GitHub](https://github.com/eduardogd09/ms-av-03).
