#!/bin/bash

# Defaults
DEFAULT_START=50
DEFAULT_END=80

# Read arguments or set defaults
START=${1:-$DEFAULT_START}
END=${2:-$DEFAULT_END}

NODE_PREFIX="node"

# Clock sync command to run on each node
CMD='for i in 1 2 3; do sudo ntpdate -p 8 192.168.3.254; done'

# Loop through nodes and run sync
for ((i=START; i<=END; i++)); do
  NODE="${NODE_PREFIX}${i}"
  echo "Synchronizing time on $NODE..."
  ssh "$NODE" "$CMD"
  if [ $? -eq 0 ]; then
    echo "$NODE synchronized successfully."
  else
    echo "Failed to synchronize $NODE."
  fi
done
