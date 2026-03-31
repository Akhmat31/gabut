#!/usr/bin/env bash
# ─────────────────────────────────────────────────────────────────────────────
#  quick-setup.sh — Image Service Quick Setup
#  Project : com.anekamanisan.imageservice
#  Date    : 30-03-2026
#
#  Usage:
#    chmod +x quick-setup.sh
#    ./quick-setup.sh [--skip-db] [--skip-build] [--run]
#
#  Flags:
#    --skip-db      Skip database creation step
#    --skip-build   Skip Maven build step
#    --run          Start the server after build
# ─────────────────────────────────────────────────────────────────────────────

set -euo pipefail

# ── Colours ──────────────────────────────────────────────────────────────────
RED='\033[0;31m'; GREEN='\033[0;32m'; YELLOW='\033[1;33m'
CYAN='\033[0;36m'; BOLD='\033[1m'; RESET='\033[0m'

info()    { echo -e "${CYAN}[INFO]${RESET}  $*"; }
success() { echo -e "${GREEN}[OK]${RESET}    $*"; }
warn()    { echo -e "${YELLOW}[WARN]${RESET}  $*"; }
error()   { echo -e "${RED}[ERROR]${RESET} $*"; exit 1; }

# ── Parse flags ──────────────────────────────────────────────────────────────
SKIP_DB=false
SKIP_BUILD=false
RUN_AFTER=false

for arg in "$@"; do
  case $arg in
    --skip-db)    SKIP_DB=true ;;
    --skip-build) SKIP_BUILD=true ;;
    --run)        RUN_AFTER=true ;;
  esac
done

# ── Banner ───────────────────────────────────────────────────────────────────
echo -e "${BOLD}"
echo "╔══════════════════════════════════════════════════════╗"
echo "║    Image Service  —  AnekaManisan  [2026-03-30]      ║"
echo "║    Quick Setup Script                                 ║"
echo "╚══════════════════════════════════════════════════════╝"
echo -e "${RESET}"

# ── 1. Check Java ─────────────────────────────────────────────────────────────
info "Checking Java..."
success "Java OK (version $JAVA_VER)"

# ── 2. Check Maven ────────────────────────────────────────────────────────────
info "Checking Maven..."
if ! command -v mvn &>/dev/null; then
  warn "Maven not found in PATH — trying Maven Wrapper (./mvnw)..."
  if [ ! -f "./mvnw" ]; then
    error "Neither 'mvn' nor './mvnw' found.\n  Install: sudo apt install maven  OR  brew install maven"
  fi
  MVN="./mvnw"
else
  MVN="mvn"
fi
success "Maven OK → $MVN"

# ── 3. Check MySQL ────────────────────────────────────────────────────────────
if [ "$SKIP_DB" = false ]; then
  info "Checking MySQL client..."
  if ! command -v mysql &>/dev/null; then
    warn "MySQL client not found. Skipping DB setup. (Use --skip-db to suppress this warning)"
    SKIP_DB=true
  fi
fi

# ── 4. Database setup ─────────────────────────────────────────────────────────
if [ "$SKIP_DB" = false ]; then
  info "Setting up database 'image_service'..."

  read -rp "  MySQL host     [localhost]: " DB_HOST
  DB_HOST="${DB_HOST:-localhost}"

  read -rp "  MySQL port     [3306]:      " DB_PORT
  DB_PORT="${DB_PORT:-3306}"

  read -rp "  MySQL user     [root]:      " DB_USER
  DB_USER="${DB_USER:-root}"

  read -rsp "  MySQL password:             " DB_PASS
  echo ""

  if mysql -h"$DB_HOST" -P"$DB_PORT" -u"$DB_USER" -p"$DB_PASS" < schema.sql 2>/dev/null; then
    success "Database 'image_service' and table 'server_gambar' created."
  else
    warn "Database setup failed. Check credentials or run schema.sql manually."
  fi

  # Patch application.properties
  PROPS="src/main/resources/application.properties"
  if [ -f "$PROPS" ]; then
    sed -i.bak \
      -e "s|localhost:3306|${DB_HOST}:${DB_PORT}|g" \
      -e "s|spring.datasource.username=.*|spring.datasource.username=${DB_USER}|" \
      -e "s|spring.datasource.password=.*|spring.datasource.password=${DB_PASS}|" \
      "$PROPS"
    success "application.properties updated."
  fi
fi

# ── 5. Maven Build ────────────────────────────────────────────────────────────
if [ "$SKIP_BUILD" = false ]; then
  info "Building project with Maven (skip tests)..."
  $MVN clean package -DskipTests -q && success "Build successful → target/imageservice.jar" \
                                     || error "Build failed. Check output above."
fi

# ── 6. Run ────────────────────────────────────────────────────────────────────
if [ "$RUN_AFTER" = true ]; then
  info "Starting Image Service on http://localhost:3451 ..."
  java -jar target/imageservice.jar
fi

# ── Done ──────────────────────────────────────────────────────────────────────
echo ""
echo -e "${GREEN}${BOLD}Setup complete!${RESET}"
echo ""
echo -e "  ${BOLD}Run manually:${RESET}     java -jar target/imageservice.jar"
echo -e "  ${BOLD}Health check:${RESET}     curl http://localhost:3451/health"
echo -e "  ${BOLD}Get token:${RESET}        curl -X POST http://localhost:3451/auth/token \\"
echo -e "                        -H 'Content-Type: application/json' \\"
echo -e "                        -d '{\"session_usr\":1001}'"
echo -e "  ${BOLD}List images:${RESET}      curl http://localhost:3451/images \\"
echo -e "                        -H 'Authorization: Bearer <token>'"
echo ""
