#!/bin/sh
set -e

create_topic() {
  topic="$1"
  partitions="$2"
  attempt=1
  while [ "$attempt" -le 10 ]; do
    if kafka-topics --bootstrap-server kafka:29092 --create --if-not-exists \
         --topic "$topic" --partitions "$partitions" --replication-factor 1; then
      echo "Topic ready: $topic (partitions=$partitions)"
      return 0
    fi
    echo "Attempt $attempt failed for $topic; retrying in 5s..."
    attempt=$((attempt + 1))
    sleep 5
  done
  echo "Failed to create topic $topic"
  exit 1
}

echo "Creating Kafka topics for SaaS Billing Platform..."
create_topic "usage-events" 6
create_topic "billing-events" 3
create_topic "payment-events" 3
echo "Kafka topics ready:"
kafka-topics --bootstrap-server kafka:29092 --list
