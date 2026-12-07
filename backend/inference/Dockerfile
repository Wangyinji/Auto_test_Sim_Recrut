FROM python:3.12-slim-bookworm
WORKDIR /app
COPY backend/inference/requirements.txt /app/requirements.txt
RUN pip install --no-cache-dir -r requirements.txt
COPY offline-ml/src/simrecrut_ml /app/offline/src/simrecrut_ml
COPY backend/inference/app /app/app
ENV PYTHONPATH=/app/offline/src:/app \
    PYTHONDONTWRITEBYTECODE=1 \
    CUDA_VISIBLE_DEVICES=-1 \
    MODEL_ARTIFACTS_PATH=/app/model_artifacts
RUN useradd --system --uid 10002 --home-dir /app simrecrut \
    && mkdir -p /app/model_artifacts \
    && chown -R simrecrut:simrecrut /app/model_artifacts
USER simrecrut
EXPOSE 8000
CMD ["/bin/sh", "-c", "python -m app.core.model_bundle && exec uvicorn app.api.main:app --host 0.0.0.0 --port \"${PORT:-8000}\" --no-access-log"]
