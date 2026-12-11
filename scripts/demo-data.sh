#!/usr/bin/env bash
# Ekran görüntüleri için örnek veri.
# Ayrı bir veritabanı (~/.listify/demo.db) kullanır; kendi hesaplarına ve görevlerine dokunmaz.
# "demo" kullanıcısını (şifre: listify-demo) bugüne göre doldurur ve Listify'ı bu veritabanıyla açar.
#
# Kullanım (proje klasöründen):   ./scripts/demo-data.sh
set -euo pipefail
cd "$(dirname "$0")/.."
export LISTIFY_DB_PATH="$HOME/.listify/demo.db"
mvn -q compile exec:java -Dexec.mainClass=com.mycompany.listify.DemoData
mvn -q javafx:run
