#!/usr/bin/env bash
#
# Pipeline local de qualidade: build com todos os testes, sobe a aplicação no Docker,
# faz um smoke test pela API e derruba tudo. Termina com código 0 só se tudo passar.
#
#   bash scripts/verificar.sh
#
# Precisa de: Docker ligado e curl. Roda no Git Bash (Windows), Linux e macOS.
#
# O compose sobe ISOLADO do ambiente de desenvolvimento: outro nome de projeto (logo, outros
# containers e outro volume) e outras portas. O banco de desenvolvimento não é tocado, e o
# volume da verificação é apagado no fim.

set -euo pipefail

cd "$(dirname "$0")/.."

export COMPOSE_PROJECT_NAME=fintrack-verificacao
export DB_PORTA=55433
export API_PORTA=58081
API="http://localhost:${API_PORTA}"

passo() { printf '\n==> %s\n' "$*"; }
ok() { printf '    ok: %s\n' "$*"; }
falhar() { printf '\nFALHOU: %s\n' "$*" >&2; exit 1; }

# Lê um campo simples de um JSON (texto, número ou booleano), sem depender do jq.
campo() { sed -n "s/.*\"$1\" *: *\"\{0,1\}\([^\",}]*\).*/\1/p" | head -n 1; }

# Faz a requisição, guarda o corpo em $CORPO e confere o status HTTP.
CORPO=""
chamar() {
  local esperado=$1; shift
  local saida status
  saida=$(curl -s -w '\n%{http_code}' "$@") || falhar "curl não conseguiu falar com a API ($*)"
  status=${saida##*$'\n'}
  CORPO=${saida%$'\n'*}
  [[ "$status" == "$esperado" ]] || falhar "esperado HTTP $esperado, recebido $status em: $* -> $CORPO"
}

derrubar() {
  passo "Derrubando o compose da verificação (containers e volume)"
  docker compose --progress quiet down -v --remove-orphans || true
}

# ---------------------------------------------------------------------------
passo "1/4 Build e testes: ./mvnw clean verify"
./mvnw -B -q clean verify
ok "build verde (testes + cobertura mínima)"

# ---------------------------------------------------------------------------
passo "2/4 Subindo API + PostgreSQL (docker compose up --build --wait)"
if [[ ! -f .env ]]; then
  cp .env.example .env
  ok ".env criado a partir do .env.example"
fi
trap derrubar EXIT
# --wait: só volta quando os healthchecks do banco e da API estiverem "healthy"
docker compose --progress quiet up -d --build --wait --wait-timeout 180
ok "containers saudáveis em ${API}"

# ---------------------------------------------------------------------------
passo "3/4 Smoke test"
chamar 200 "${API}/actuator/health"
[[ "$(campo status <<< "$CORPO")" == "UP" ]] || falhar "health não está UP: $CORPO"
ok "health UP"

chamar 401 "${API}/api/v1/contas"
ok "sem token: 401"

EMAIL="smoke-$(date +%s)-${RANDOM}@exemplo.com"
CREDENCIAIS="{\"email\":\"${EMAIL}\",\"senha\":\"senha-do-smoke-test\"}"
chamar 201 -X POST "${API}/api/v1/auth/registro" -H 'Content-Type: application/json' -d "$CREDENCIAIS"
ok "registro"

chamar 200 -X POST "${API}/api/v1/auth/login" -H 'Content-Type: application/json' -d "$CREDENCIAIS"
TOKEN=$(campo token <<< "$CORPO")
[[ -n "$TOKEN" ]] || falhar "login não devolveu token"
AUTH="Authorization: Bearer ${TOKEN}"
ok "login (token recebido)"

chamar 201 -X POST "${API}/api/v1/contas" -H "$AUTH" -H 'Content-Type: application/json' \
  -d '{"nome":"Conta smoke","saldoInicial":1000.00}'
CONTA=$(campo id <<< "$CORPO")

chamar 201 -X POST "${API}/api/v1/categorias" -H "$AUTH" -H 'Content-Type: application/json' \
  -d "{\"nome\":\"Smoke ${RANDOM}\",\"cor\":\"#FF8800\"}"
CATEGORIA=$(campo id <<< "$CORPO")
ok "conta e categoria criadas"

HOJE=$(date +%Y-%m-%d)
chamar 201 -X POST "${API}/api/v1/lancamentos" -H "$AUTH" -H 'Content-Type: application/json' \
  -d "{\"descricao\":\"Mercado\",\"valor\":150.90,\"data\":\"${HOJE}\",\"tipo\":\"DESPESA\",\"contaId\":\"${CONTA}\",\"categoriaId\":\"${CATEGORIA}\"}"
ok "lançamento criado"

ANO=$(date +%Y); MES=$((10#$(date +%m)))
chamar 200 "${API}/api/v1/relatorios/mensal?ano=${ANO}&mes=${MES}" -H "$AUTH"
DESPESAS=$(campo totalDespesas <<< "$CORPO")
[[ "$DESPESAS" == "150.9" || "$DESPESAS" == "150.90" ]] || falhar "relatório com totalDespesas=$DESPESAS, esperado 150.90"
ok "relatório mensal: totalDespesas = ${DESPESAS}"

chamar 200 "${API}/api/v1/relatorios/mensal/csv?ano=${ANO}&mes=${MES}" -H "$AUTH"
grep -q "DESPESA" <<< "$CORPO" || falhar "CSV do relatório sem a linha da despesa: $CORPO"
ok "relatório em CSV"

# ---------------------------------------------------------------------------
passo "4/4 Tudo certo"
# o trap derruba o compose na saída, com sucesso ou com falha
