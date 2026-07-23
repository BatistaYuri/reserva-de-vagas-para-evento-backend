# Reserva de Vagas para Eventos

Backend REST para catálogo de eventos, autenticação de usuários, reservas com
controle concorrente de capacidade e envio assíncrono de notificações.


## Pré-requisitos

Para a forma recomendada de execução:

- Docker;
- Docker Compose.

Para executar a aplicação diretamente na máquina:

- Java 17;
- Docker, usado também pelos testes de integração;
- PostgreSQL, RabbitMQ e Redis acessíveis conforme as variáveis de ambiente.

O projeto inclui o Maven Wrapper, portanto não é necessário instalar o Maven.

## Executar com Docker Compose

1. Crie o arquivo local de configuração:

   ```bash
   cp .env.example .env
   ```

2. Construa as imagens e inicie PostgreSQL, Redis, RabbitMQ, API e worker:

   ```bash
   docker compose up --build
   ```

3. Verifique se a API está disponível:

   ```bash
   curl http://localhost:8080/api/v1/health
   ```

   Resposta esperada:

   ```json
   {"status":"UP"}
   ```

A API fica disponível em `http://localhost:8080`. O painel de gerenciamento do
RabbitMQ fica em `http://localhost:15672`, com usuário e senha
`event_reservation` no ambiente local.

Para executar os serviços em segundo plano:

```bash
docker compose up --build -d
docker compose logs -f api worker
```

Para encerrar os contêineres:

```bash
docker compose down
```

Os dados do PostgreSQL ficam no volume `postgres-data`. Para também remover os
dados locais:

```bash
docker compose down -v
```

## Testar a API

### Usando o Postman

A forma mais rápida de explorar o fluxo completo é importar a collection
[`event-catalog.postman_collection.json`](./event-catalog.postman_collection.json)
no Postman:

1. Abra o Postman e selecione **Import**.
2. Escolha o arquivo `event-catalog.postman_collection.json`.
3. Inicie a API em `http://localhost:8080` ou ajuste a variável de coleção
   `baseUrl`.
4. Execute **Cadastrar usuário** e depois **Login**. O JWT retornado será salvo
   automaticamente na variável de coleção `accessToken`.
5. Em **Eventos**, execute **Listar eventos**. A collection já possui um
   `eventId` inicial, que pode ser substituído por outro ID retornado.
6. Execute **Criar reserva**. O ID retornado será salvo automaticamente em
   `reservationId`, podendo ser usado em **Buscar minha reserva por ID**.

A collection contém requests de health check, autenticação, catálogo de eventos
e reservas. As rotas protegidas enviam o JWT no header
`Authorization: Bearer {{accessToken}}`. A criação de reserva usa o usuário
identificado pelo token e não envia corpo na requisição.


## Executar os testes

Os testes de integração usam Testcontainers e exigem um Docker funcional:

```bash
./mvnw test
```

Para gerar o pacote:

```bash
./mvnw package
```

O artefato é criado no diretório `target/`.

### Teste de concorrência com k6

Este cenário executa 1.000 usuários autenticados contra os três eventos criados
pela carga inicial do Flyway. Ele usa API, PostgreSQL, Redis, RabbitMQ e worker
reais em um projeto Docker Compose isolado.

O frontend não participa deste teste. O objetivo é medir a disputa concorrente
na API e verificar as garantias persistidas no PostgreSQL:

```bash
./load-tests/run.sh
```


## Perfis da aplicação

- `api`: expõe os endpoints HTTP e usa PostgreSQL, RabbitMQ e Redis;
- `worker`: publica e consome notificações usando PostgreSQL e RabbitMQ;
- `default`: executa os dois papéis, indicado para desenvolvimento e testes.


## Aplicação em produção

A aplicação foi publicada na Railway e está disponível em:
[https://event-frontend-production-eda0.up.railway.app/events](https://event-frontend-production-eda0.up.railway.app/events).


## Sobre o desafio

### Decisões de modelagem e arquitetura

- Parti dos requisitos do desafio e usei plataformas consolidadas, como
  Ticketmaster e Ingresso.com, como referências para não reinventar fluxos já
  conhecidos.
- Modelei primeiro as entidades essenciais — usuário, evento, reserva e
  notificação — e os endpoints necessários para autenticação, visualização do
  catálogo e reserva de vagas.
- Escolhi um monólito modular, organizado por funcionalidades, para manter a
  simplicidade do deploy sem abrir mão da separação de responsabilidades.
- Adotei o PostgreSQL porque os dados são altamente relacionados e exigem
  consistência, especialmente no controle concorrente de vagas e na prevenção
  de reservas duplicadas.
- Usei o Redis para cache do catálogo e rate limiting distribuído, mantendo o
  PostgreSQL como fonte da verdade.
- Separei API e worker por perfis, mas ambos são executados a partir do mesmo
  artefato.

### Trade-offs assumidos

- O RabbitMQ adicionou mais complexidade do que seria necessária para o escopo
  atual. Ainda assim, optei por ele para desacoplar a reserva do envio de
  confirmações, evitar processamentos concorrentes da mesma notificação e
  facilitar a inclusão futura de outros canais, como WhatsApp.
- O Redis funciona em modo fail-open: sua indisponibilidade não impede uma
  reserva válida, mas desativa temporariamente os benefícios de cache e rate
  limiting.
- O monólito modular simplifica desenvolvimento e deploy, embora API e worker
  continuem vinculados ao mesmo ciclo de versões.

### O que faria diferente com mais tempo

- Criar endpoints para cadastro e gerenciamento de eventos.
- Integrar um provedor para realizar o envio real de e-mails.
- Evoluir a reserva para um fluxo com retenção temporária de vagas, incluindo
  estados como `HELD`, `CONFIRMED`, `EXPIRED` e `CANCELLED`, com expiração
  auxiliada pelo Redis.
- Usar recursos como Cloudflare Waiting Room e geolocalização para lidar com
  picos de acesso e aproximar usuários da infraestrutura mais adequada.
- Adicionar observabilidade com métricas, tracing, logs estruturados e health
  checks das dependências.
- Armazenar o JWT em cookie `HttpOnly` e `Secure`, com a proteção contra CSRF
  adequada.

### Uso de Inteligência Artificial

Durante o desenvolvimento deste projeto, utilizei o **Codex** como ferramenta de apoio em diferentes níveis ao longo do trabalho.

Implementei manualmente todos os requisitos mínimos previstos para o desafio, além de alguns diferenciais que considerei importantes desde o início. Nessa etapa, a inteligência artificial foi utilizada principalmente para revisão de código, criação de testes e validação das decisões técnicas adotadas.

Essa evolução pode ser observada no histórico inicial do repositório, especialmente nos arquivos de planejamento e instruções em Markdown presentes nas primeiras branches.

Após a conclusão do fluxo principal da aplicação, passei a utilizar a IA de forma mais ativa para acelerar a implementação de funcionalidades adicionais e melhorias que não faziam parte do caminho crítico do desafio. Parte desse trabalho envolveu geração e alteração de código orientadas por prompts específicos.

Todo código gerado com auxílio da IA foi revisado, testado e ajustado antes de ser incorporado ao projeto. As decisões de arquitetura, definição de escopo, priorização das funcionalidades e validação do resultado final permaneceram sob minha responsabilidade.
