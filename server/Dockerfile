FROM python:3.12-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1

WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt \
    && useradd --system --create-home app \
    && mkdir -p /data \
    && chown app:app /data

COPY app.py .

# Railway mounts persistent volumes with root ownership; run as root so SQLite
# can create and update the database under /data.
EXPOSE 8000
CMD ["uvicorn", "app:app", "--host", "0.0.0.0", "--port", "8000"]
