#!/bin/sh
set -e

echo "Creating Kafka topics for SaaS Billing Platform..."
kafka-topics --bootstrap-server kafka:29092 --create --if-not-exists --topic usage-events --partitions 6 --replication-factor 1
kafka-topics --bootstrap-server kafka:29092 --create --if-not-exists --topic billing-events --partitions 3 --replication-factor 1
kafka-topics --bootstrap-server kafka:29092 --create --if-not-exists --topic payment-events --partitions 3 --replication-factor 1
echo "Kafka topics ready:"
kafka-topics --bootstrap-server kafka:29092 --list
