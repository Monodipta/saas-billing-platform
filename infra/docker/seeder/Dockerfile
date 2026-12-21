FROM python:3.12-slim
WORKDIR /seeder
RUN pip install --no-cache-dir requests==2.32.3 psycopg2-binary==2.9.10
COPY seed.py .
CMD ["python", "-u", "seed.py"]
