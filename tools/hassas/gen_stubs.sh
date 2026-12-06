#!/usr/bin/env sh
# Génère rassad_pb2.py et rassad_pb2_grpc.py à partir de contracts/rassad.proto
# Usage : sh gen_stubs.sh [dossier_des_contrats]   (par défaut ../../contracts)
set -e
cd "$(dirname "$0")"
CONTRACTS="${1:-../../contracts}"
python -m grpc_tools.protoc -I "$CONTRACTS" --python_out=. --grpc_python_out=. "$CONTRACTS/rassad.proto"
echo "stubs générés"
