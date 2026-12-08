# MS-AV-03 — Sistema de gerenciamento de chamados

O sistema recebe solicitações de clientes de uma operadora de internet e encaminha chamados técnicos e financeiros ao setor responsável. A triagem e os setores operam com APIs próprias e se comunicam por Kafka. [Enunciado oficial](https://github.com/esensato/ms-2026-02/blob/main/MS-AV-03-Microservi%C3%A7os-Kafka.md).

## Arquitetura

```mermaid
flowchart LR
    Cliente -->|REST| Ticket[Ticket Service]
    Config[Config Server] -. configuração .-> Ticket
    Config -. configuração .-> Tecnico[Technical Service]
    Config -. configuração .-> Financeiro[Financial Service]
    Ticket -->|publicação| Kafka[(Kafka KRaft)]
    Kafka -->|chamado-tecnico| Tecnico
    Kafka -->|chamado-financeiro| Financeiro
    Ticket --> H2T[(H2 ticket)]
    Tecnico --> H2Tec[(H2 technical)]
    Financeiro --> H2F[(H2 financial)]
```

| Componente | Porta no host | Função |
| --- | --- | --- |
| Config Server | 8888 | Configuração centralizada via perfil `native` e arquivos em `classpath:/config-repo` |
| Ticket Service | 8081 | Triagem, histórico e publicação |
| Technical Service | 8082 | Consumo e atendimento técnico |
| Financial Service | 8083 | Consumo e atendimento financeiro |
| Kafka | 9092 | Broker KRaft. Na rede do Compose, os serviços usam `kafka:29092` e o controlador usa 29093 |

As portas publicadas estão vinculadas a `127.0.0.1`. O inicializador `kafka-init` cria os dois tópicos após o broker ficar disponível. Os serviços de atendimento aguardam a inicialização dos tópicos e a disponibilidade do Config Server. O perfil `docker` seleciona o endereço interno do broker e o diretório `/data`.

## Tecnologias e pré-requisitos

Java 21, Maven 3.9.11, Spring Boot 3.5.8, Spring Cloud 2025.0.1, Spring Data JPA 3.5.6, Spring Kafka 3.3.11, H2 2.3.232 e Apache Kafka 4.1.2. O Maven agrega quatro módulos e empacota os serviços em JARs executáveis. [Compatibilidade Spring Boot e Spring Cloud](https://spring.io/blog/2025/12/17/spring-cloud-2025-0-1-aka-northfields-has-been-released).

Use Docker Desktop com Compose v2 ou superior e suporte a containers Linux, acesso às imagens e aos repositórios de dependências durante o build, portas do host livres e Windows PowerShell 5.1 para o Smoke-Test. O build usa o JDK e o Maven das imagens Docker.

## Iniciar, homologar e encerrar

Execute na raiz do projeto. Cada imagem da aplicação roda `mvn verify` durante o build. O inicializador de tópicos pode aparecer como `Exited (0)` após concluir seu trabalho.

```powershell
foreach ($servico in 'config-server', 'ticket-service', 'technical-service', 'financial-service') {
    docker compose build $servico
    if ($LASTEXITCODE -ne 0) { throw "Falha no build de $servico" }
}
docker compose up -d --wait
if ($LASTEXITCODE -ne 0) { throw 'Falha ao iniciar a pilha' }
docker compose ps -a
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Smoke-Test.ps1
```

O Smoke-Test verifica a saúde dos quatro microsserviços, o ambiente `docker` servido pelo Config Server e o fluxo dos dez endpoints. Cria dois chamados com UUIDs novos, aguarda até 30 segundos por setor, confere as atualizações e exige HTTP 404 nas consultas cruzadas. Os chamados de teste permanecem nos bancos. O script retorna 0 quando passa e 1 na primeira falha, com a etapa e o motivo. Use `-TimeoutConsumoSegundos 60` para alterar a espera por setor.

Em caso de falha, consulte os logs antes de encerrar. `docker compose down` encerra os containers e preserva os volumes nomeados.

```powershell
docker compose logs --tail=100 config-server ticket-service technical-service financial-service kafka kafka-init
docker compose down
```

## API REST

| Serviço | Método e caminho | Resultado |
| --- | --- | --- |
| Triagem | `POST /api/chamados` | Abre chamado, publica no Kafka e retorna 201 com `Location` |
| Triagem | `GET /api/chamados/{id}` | Consulta chamado |
| Triagem | `GET /api/chamados` | Lista chamados |
| Triagem | `GET /api/chamados/{id}/historico` | Lista eventos de abertura e encaminhamento |
| Técnico | `PUT /api/chamados/tecnico/{id}` | Atualiza os dados técnicos |
| Técnico | `GET /api/chamados/tecnico/{id}` | Consulta chamado técnico |
| Técnico | `GET /api/chamados/tecnico` | Lista chamados técnicos |
| Financeiro | `PUT /api/chamados/financeiro/{id}` | Atualiza os dados financeiros |
| Financeiro | `GET /api/chamados/financeiro/{id}` | Consulta chamado financeiro |
| Financeiro | `GET /api/chamados/financeiro` | Lista chamados financeiros |

GET e PUT bem-sucedidos retornam 200. Os serviços retornam 400 para entradas inválidas e 404 para UUID válido sem registro. Uma falha ao confirmar o envio ao Kafka pode retornar 503 na triagem.

### Abrir, consultar e atualizar

O POST exige os cinco campos do exemplo. O Ticket Service gera `id` e `dataAbertura` e inicializa `status` como `ABERTO`. `FECHADO` é um valor do domínio. O enunciado não prevê uma rota de fechamento. Os campos setoriais começam nulos. O PUT substitui os campos do setor, com campos omitidos voltando a nulo, e preserva `id`, `nomeCliente` e `descricao`.

```powershell
$triagem = 'http://localhost:8081/api/chamados'
$tecnico = 'http://localhost:8082/api/chamados/tecnico'
$financeiro = 'http://localhost:8083/api/chamados/financeiro'

$chamados = @{}
foreach ($categoria in 'TECNICO', 'FINANCEIRO') {
    $abertura = @{
        nomeCliente = 'Cliente de exemplo'
        email = 'cliente@example.com'
        telefone = '11999990000'
        categoria = $categoria
        descricao = "Solicitacao $categoria"
    } | ConvertTo-Json
    $chamados[$categoria] = Invoke-RestMethod $triagem -Method Post -ContentType 'application/json' -Body $abertura
}
$idT = $chamados.TECNICO.id
$idF = $chamados.FINANCEIRO.id
Invoke-RestMethod $triagem
Invoke-RestMethod "$triagem/$idT"
Invoke-RestMethod "$triagem/$idT/historico"

# Aguarde o consumo antes dos PUTs. O Smoke-Test faz essa espera automaticamente.
Invoke-RestMethod "$tecnico/$idT"
Invoke-RestMethod "$financeiro/$idF"

$dadosTecnicos = @{
    tipoConexao = 'FIBRA'
    velocidadeContratada = 300
    velocidadeInformada = 0
    possuiSinal = $false
    enderecoInstalacao = 'Rua 1'
    necessitaVisita = $true
} | ConvertTo-Json
$dadosFinanceiros = @{
    numeroFatura = 'F-001'
    valorFatura = 125.50
    dataVencimento = '2026-12-20'
    dataPagamento = '2026-12-07'
    formaPagamento = 'PIX'
} | ConvertTo-Json
Invoke-RestMethod "$tecnico/$idT" -Method Put -ContentType 'application/json' -Body $dadosTecnicos
Invoke-RestMethod "$financeiro/$idF" -Method Put -ContentType 'application/json' -Body $dadosFinanceiros
Invoke-RestMethod $tecnico
Invoke-RestMethod $financeiro
```

`tipoConexao` aceita `FIBRA`, `RADIO` ou `CABO`. As velocidades são inteiros em Mbps. `possuiSinal` e `necessitaVisita` são booleanos. `formaPagamento` aceita `PIX`, `BOLETO` ou `CARTAO`. As datas financeiras usam `AAAA-MM-DD` e `valorFatura` é decimal, com até duas casas fracionárias.

## Kafka, persistência e decisões técnicas

- `TECNICO` vai para `chamado-tecnico` e `FINANCEIRO` para `chamado-financeiro`. O UUID é a chave Kafka. O JSON tem apenas `id`, `nomeCliente` e `descricao`. Cada setor usa grupo próprio e consome somente seu tópico.
- O POST aguarda o ACK do broker. A materialização no setor ocorre de forma assíncrona. A inserção por UUID ausente preserva registros e atualizações em caso de reentrega.
- Cada atendimento usa H2 em arquivo, com JPA e um volume exclusivo. No Compose os caminhos são `/data/ticket`, `/data/technical` e `/data/financial` nos respectivos containers. O Kafka tem volume próprio. A validação de persistência da triagem incluiu reinicialização com o mesmo arquivo H2.
- O histórico foi definido como dois eventos persistidos na triagem. `ABERTURA` tem data de abertura. `ENCAMINHAMENTO` tem data e tópico após o ACK.
- Os commits de H2 e Kafka são independentes. Uma falha de commit no H2 após o ACK ou a perda da confirmação pode deixar uma mensagem no broker sem registro correspondente na triagem.

## Evidências e estado da entrega

- **Fase 1.** `mvn verify` terminou com sucesso e três testes aprovados na triagem. A execução dos JARs com Kafka 4.1.2 local confirmou a configuração remota, os quatro endpoints, a persistência após reinício e o consumo de mensagens com os três campos esperados nos dois tópicos.
- **Fase 2.** `mvn verify` terminou com sucesso no Config Server e nos dois setores, com um teste aprovado por setor. O fluxo local com Kafka KRaft confirmou publicação, consumo, H2 independente, consultas, atualizações e HTTP 404 nos GETs cruzados. Os testes com Kafka incorporado também verificaram reentrega sem duplicação.
- **Fase 3.** Revisão estática concluída. No PowerShell 5.1, respostas HTTP simuladas confirmaram 20 verificações no cenário de sucesso (código 0) e a interrupção no cenário de serviço indisponível (código 1).

**Homologação manual aprovada em 07/12/2026.** O usuário confirmou o build dos quatro microsserviços, a inicialização da pilha completa via Docker Compose, a operação do Config Server e do Kafka e a associação dos consumidores aos tópicos correspondentes. O Smoke-Test executado contra os containers retornou código 0. A pilha foi encerrada com sucesso. [Repositório publicado e verificado no GitHub](https://github.com/eduardogd09/ms-av-03).

Consulte a [matriz de requisitos e evidências](docs/REVISAO-FINAL.md).
