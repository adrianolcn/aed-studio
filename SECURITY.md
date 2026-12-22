# Segurança

## Segredos

Nunca faça commit de:

- `.env`;
- senhas de banco;
- tokens pessoais;
- chaves privadas;
- certificados;
- secrets reais de JWT.

Use `.env.example` apenas como modelo.

## JWT

Use um `JWT_SECRET` forte, preferencialmente gerado com:

```bash
openssl rand -base64 64
```

No PowerShell:

```powershell
[Convert]::ToBase64String((1..64 | ForEach-Object { [byte](Get-Random -Max 256) }))
```

Sem chave própria, a aplicação só sobe nos perfis `dev`, `test` e `e2e`, com uma chave aleatória que muda a cada execução. Os valores de exemplo que já estiveram neste repositório são recusados.

## Tentativas de Login

`POST /api/auth/login` aceita, a cada 15 minutos, 5 tentativas sem sucesso por conta a partir do mesmo endereço e 100 por endereço. Acima disso responde `429` com `Retry-After`. Ajuste com `LOGIN_MAX_ATTEMPTS_PER_ACCOUNT`, `LOGIN_MAX_ATTEMPTS_PER_ADDRESS` e `LOGIN_WINDOW_MINUTES`.

Limites conhecidos:

- a contagem fica na memória de cada instância: reiniciar zera e, com N instâncias, o limite efetivo é até N vezes maior;
- o endereço é o da conexão, e `X-Forwarded-For` é ignorado. Atrás de um proxy reverso ou da rede do Docker, os alunos podem aparecer com o mesmo endereço, e as tentativas de um contam para os outros: aumente o limite por endereço e aplique o limite por cliente no próprio proxy.

## Sandbox de Código

O modo `local` é adequado para desenvolvimento e testes controlados. A aplicação recusa esse modo fora dos perfis `dev`, `test` e `e2e`.

Para uso público, configure:

```dotenv
CODE_SANDBOX_MODE=docker
CODE_SANDBOX_TIMEOUT_SECONDS=5
CODE_SANDBOX_DOCKER_IMAGE=eclipse-temurin:17-jdk
CODE_SANDBOX_DOCKER_CPUS=0.5
CODE_SANDBOX_DOCKER_MEMORY=128m
CODE_SANDBOX_DOCKER_PIDS_LIMIT=64
```

O Docker deve rodar sem rede:

```bash
docker run --rm --network none eclipse-temurin:17-jdk java -version
```

## CORS

Em desenvolvimento, use origens explícitas:

```dotenv
CORS_ORIGINS=http://localhost:5500,http://127.0.0.1:5500
```

Para mobile na rede local, use padrões controlados:

```dotenv
CORS_ORIGIN_PATTERNS=http://localhost:*,http://127.0.0.1:*,http://192.168.*.*:*,http://10.*.*.*:*
```

## Relato de Vulnerabilidade

Se encontrar uma falha de segurança, abra uma issue privada ou comunique o mantenedor antes de publicar detalhes.
