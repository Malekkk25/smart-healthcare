# Contexte de build : la racine du dépôt (le contrat veille.proto vit dans /contracts)
FROM python:3.11-slim
WORKDIR /app
COPY tools/capteurs/requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY contracts/veille.proto /contracts/veille.proto
COPY contracts/seed/patients.json /contracts/seed/patients.json
COPY tools/capteurs/ .
RUN sh gen_stubs.sh /contracts
ENV PATIENTS_FILE=/contracts/seed/patients.json
ENTRYPOINT ["python", "simulate.py"]
