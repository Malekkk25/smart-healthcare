# Contexte de build : la racine du dépôt
FROM python:3.11-slim
WORKDIR /app
COPY services/fatin/requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY services/fatin/app ./app
EXPOSE 8086
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8086"]
