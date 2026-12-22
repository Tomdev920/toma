#!/bin/bash
for i in $(seq 1 20); do
  sleep 30
  out=$(python3 /workspace/toma/tools/ci.py)
  echo "$out"
  echo "$out" | grep -q "in_progress\|queued" || break
done
