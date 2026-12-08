[CmdletBinding()]
param(
    [ValidateRange(1, 300)]
    [int]$TimeoutConsumoSegundos = 30
)

$ErrorActionPreference = 'Stop'
$etapa = 'Inicializacao'
$aprovadas = 0

function Aprovar([string]$Mensagem) {
    Write-Host "[PASSOU] $Mensagem"
    $script:aprovadas++
}

function Confirmar([bool]$Condicao, [string]$Mensagem) {
    if (-not $Condicao) { throw $Mensagem }
}

function Chamar-Api {
    param(
        [string]$Uri,
        [string]$Metodo = 'GET',
        [int]$Esperado = 200,
        [hashtable]$Dados,
        [int]$TimeoutSegundos = 30,
        [switch]$AceitarNaoEncontrado
    )

    $opcoes = @{
        Uri = $Uri
        Method = $Metodo
        Headers = @{ Accept = 'application/json' }
        TimeoutSec = $TimeoutSegundos
        UseBasicParsing = $true
        ErrorAction = 'Stop'
    }
    if ($PSBoundParameters.ContainsKey('Dados')) {
        $opcoes.ContentType = 'application/json; charset=utf-8'
        $opcoes.Body = $Dados | ConvertTo-Json -Depth 5 -Compress
    }
    try {
        $resposta = Invoke-WebRequest @opcoes
    } catch {
        $http = $_.Exception.Response
        if ($null -eq $http) { throw "$Metodo $Uri falhou. $($_.Exception.Message)" }
        $status = [int]$http.StatusCode
        if ($AceitarNaoEncontrado -and ($status -eq 404)) { return }
        if ($status -ne $Esperado) {
            throw "$Metodo $Uri retornou HTTP $status. Esperado HTTP $Esperado."
        }
        return
    }

    $status = [int]$resposta.StatusCode
    Confirmar ($status -eq $Esperado) "$Metodo $Uri retornou HTTP $status. Esperado HTTP $Esperado."
    if ($resposta.Content) { return ($resposta.Content | ConvertFrom-Json) }
}

function Confirmar-Campos($Resposta, [hashtable]$Esperados, [string]$Contexto) {
    foreach ($campo in $Esperados.Keys) {
        $propriedade = $null
        if ($null -ne $Resposta) { $propriedade = $Resposta.PSObject.Properties[$campo] }
        if (($null -eq $propriedade) -or ($Esperados[$campo] -cne $propriedade.Value)) {
            throw "$Contexto apresentou valor inesperado ou ausente em '$campo'."
        }
    }
}

function Aguardar-Chamado([string]$Uri, [int]$Limite) {
    $id = $Uri.Substring($Uri.LastIndexOf('/') + 1)
    $relogio = [Diagnostics.Stopwatch]::StartNew()
    do {
        $restante = $Limite - $relogio.Elapsed.TotalSeconds
        if ($restante -le 0) { break }
        $limiteHttp = [int][Math]::Max(1, [Math]::Min(5, [Math]::Ceiling($restante)))
        $registro = Chamar-Api -Uri $Uri -TimeoutSegundos $limiteHttp -AceitarNaoEncontrado
        if ($null -ne $registro) { return $registro }
        if ($relogio.Elapsed.TotalSeconds -lt $Limite) { Start-Sleep -Milliseconds 500 }
    } while ($relogio.Elapsed.TotalSeconds -lt $Limite)
    throw "O chamado $id nao apareceu no setor em ate $Limite segundos. Consulte os logs do consumidor e do Kafka."
}

try {
    $config = 'http://127.0.0.1:8888'
    $ticket = 'http://127.0.0.1:8081'
    $tecnico = 'http://127.0.0.1:8082'
    $financeiro = 'http://127.0.0.1:8083'
    $api = "$ticket/api/chamados"
    $servicos = @(
        @{ Nome = 'config-server'; Url = $config }
        @{ Nome = 'ticket-service'; Url = $ticket; Porta = 8081; Banco = 'ticket' }
        @{ Nome = 'technical-service'; Url = $tecnico; Porta = 8082; Banco = 'technical'; Topico = 'chamado-tecnico' }
        @{ Nome = 'financial-service'; Url = $financeiro; Porta = 8083; Banco = 'financial'; Topico = 'chamado-financeiro' }
    )
    foreach ($servico in $servicos) {
        $etapa = "Saude de $($servico.Nome)"
        $health = Chamar-Api "$($servico.Url)/actuator/health"
        Confirmar ($health.status -ceq 'UP') "$($servico.Nome) retornou saude '$($health.status)'."
        Aprovar $etapa
    }

    foreach ($servico in ($servicos | Where-Object { $_.Banco })) {
        $nome = $servico.Nome
        $etapa = "Configuracao central de $nome"
        $ambiente = Chamar-Api "$config/$nome/docker"
        Confirmar (($ambiente.name -eq $nome) -and ($ambiente.profiles -contains 'docker')) "Ambiente inesperado para $nome."
        $propriedades = @{}
        foreach ($fonte in $ambiente.propertySources) {
            foreach ($propriedade in $fonte.source.PSObject.Properties) {
                if (-not $propriedades.ContainsKey($propriedade.Name)) {
                    $propriedades[$propriedade.Name] = $propriedade.Value
                }
            }
        }
        Confirmar ($propriedades['server.port'] -eq $servico.Porta) "Porta inesperada para $nome."
        Confirmar ($propriedades['spring.kafka.bootstrap-servers'] -ceq 'kafka:29092') "Broker interno inesperado para $nome."
        Confirmar ($propriedades['storage.directory'] -ceq '/data') "Diretorio H2 inesperado para $nome."
        $jdbc = ([string]$propriedades['spring.datasource.url']).Replace('${storage.directory:./data}', '/data')
        Confirmar ($jdbc -ceq "jdbc:h2:file:/data/$($servico.Banco)") "URL H2 inesperada para $nome."
        if ($nome -eq 'ticket-service') {
            Confirmar ($propriedades['chamados.topico-tecnico'] -ceq 'chamado-tecnico') 'Topico tecnico de publicacao incorreto.'
            Confirmar ($propriedades['chamados.topico-financeiro'] -ceq 'chamado-financeiro') 'Topico financeiro de publicacao incorreto.'
        } else {
            Confirmar ($propriedades['chamados.topico'] -ceq $servico.Topico) "Topico de consumo incorreto para $nome."
            Confirmar ($propriedades['spring.kafka.consumer.group-id'] -ceq $nome) "Grupo de consumo incorreto para $nome."
        }
        Aprovar $etapa
    }

    $hoje = [DateTime]::Today
    $casos = @(
        @{
            Categoria = 'TECNICO'; Topico = 'chamado-tecnico'; Api = "$tecnico/api/chamados/tecnico"
            Atualizacao = @{
                tipoConexao = 'FIBRA'; velocidadeContratada = 300; velocidadeInformada = 0
                possuiSinal = $false; enderecoInstalacao = 'Rua Smoke, 1'; necessitaVisita = $true
            }
        }
        @{
            Categoria = 'FINANCEIRO'; Topico = 'chamado-financeiro'; Api = "$financeiro/api/chamados/financeiro"
            Atualizacao = @{
                numeroFatura = 'SMOKE-001'; valorFatura = 125.50
                dataVencimento = $hoje.AddDays(10).ToString('yyyy-MM-dd')
                dataPagamento = $hoje.ToString('yyyy-MM-dd'); formaPagamento = 'PIX'
            }
        }
    )
    $execucao = [Guid]::NewGuid().ToString('N')
    foreach ($caso in $casos) {
        $categoria = $caso.Categoria
        $etapa = "Criacao de chamado $categoria"
        $dados = @{
            nomeCliente = 'Cliente Smoke'; email = 'smoke@example.com'; telefone = '11999990000'
            categoria = $categoria; descricao = "Smoke $categoria $execucao"
        }
        $criado = Chamar-Api -Uri $api -Metodo POST -Esperado 201 -Dados $dados
        Confirmar ($null -ne ($criado.id -as [Guid])) "POST de $categoria retornou UUID ausente ou invalido."
        $caso.Id = $criado.id
        $caso.Identidade = @{ id = $criado.id; nomeCliente = $dados.nomeCliente; descricao = $dados.descricao }
        $caso.Triagem = $dados + @{ id = $criado.id; status = 'ABERTO' }
        Confirmar-Campos $criado $caso.Triagem $etapa
        $abertura = [DateTimeOffset]::MinValue
        Confirmar ([DateTimeOffset]::TryParse([string]$criado.dataAbertura, [ref]$abertura)) 'Data de abertura ausente ou invalida.'
        Aprovar "$etapa ($($caso.Id))"
    }
    $etapa = 'Listagem de chamados na triagem'
    $lista = @(Chamar-Api $api)
    foreach ($caso in $casos) {
        Confirmar (@($lista | Where-Object { $_.id -eq $caso.Id }).Count -eq 1) "UUID $($caso.Id) ausente ou duplicado na triagem."
    }
    Aprovar $etapa

    foreach ($caso in $casos) {
        $id = $caso.Id
        $etapa = "Consulta na triagem de $id"
        Confirmar-Campos (Chamar-Api "$api/$id") $caso.Triagem $etapa
        Aprovar $etapa
        $etapa = "Historico de $id"
        $historico = @(Chamar-Api "$api/$id/historico")
        Confirmar ($historico.Count -eq 2) "Esperados dois eventos no historico de $id."
        Confirmar-Campos $historico[0] @{ evento = 'ABERTURA' } $etapa
        Confirmar-Campos $historico[1] @{ evento = 'ENCAMINHAMENTO'; topico = $caso.Topico } $etapa
        Aprovar $etapa

        $etapa = "Consumo assincrono no setor $($caso.Categoria)"
        Write-Host "[AGUARDANDO] $etapa, UUID $id, limite de $TimeoutConsumoSegundos s."
        $uri = "$($caso.Api)/$id"
        $inicial = Aguardar-Chamado $uri $TimeoutConsumoSegundos
        Confirmar-Campos $inicial $caso.Identidade $etapa
        $camposNulos = @{}
        foreach ($campo in $caso.Atualizacao.Keys) { $camposNulos[$campo] = $null }
        Confirmar-Campos $inicial $camposNulos $etapa
        Aprovar $etapa

        $etapa = "Atualizacao e consulta no setor $($caso.Categoria)"
        $esperados = $caso.Identidade + $caso.Atualizacao
        $atualizado = Chamar-Api -Uri $uri -Metodo PUT -Dados $caso.Atualizacao
        Confirmar-Campos $atualizado $esperados $etapa
        Confirmar-Campos (Chamar-Api $uri) $esperados $etapa
        Aprovar $etapa
    }

    foreach ($caso in $casos) {
        $outro = $casos | Where-Object { $_.Categoria -ne $caso.Categoria }
        $etapa = "Listagem e direcionamento no setor $($caso.Categoria)"
        $lista = @(Chamar-Api $caso.Api)
        $registros = @($lista | Where-Object { $_.id -eq $caso.Id })
        Confirmar ($registros.Count -eq 1) "UUID $($caso.Id) ausente ou duplicado no setor."
        Confirmar-Campos $registros[0] ($caso.Identidade + $caso.Atualizacao) $etapa
        Confirmar (@($lista | Where-Object { $_.id -eq $outro.Id }).Count -eq 0) "UUID $($outro.Id) apareceu no setor errado."
        Chamar-Api -Uri "$($caso.Api)/$($outro.Id)" -Esperado 404
        Aprovar "$etapa (GET cruzado retornou HTTP 404)"
    }

    Write-Host "Smoke Test aprovado. Total de verificacoes aprovadas: $aprovadas."
    exit 0
} catch {
    [Console]::Error.WriteLine("[FALHOU] $etapa. $($_.Exception.Message)")
    [Console]::Error.WriteLine("Verificacoes aprovadas antes da falha: $aprovadas.")
    exit 1
}
