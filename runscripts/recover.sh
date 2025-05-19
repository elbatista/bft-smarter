#!/bin/bash

node=$1;
id=$2
basedir=$3
appServer=$4
valSize=$5
skiplistSize=$6

sleep 40

ssh -o StrictHostKeyChecking=accept-new $node "killall -9 java"
echo "killed $node" >> $basedir/logs/execution.log;

echo "restarting replica $id on $node for recovery" >> $basedir/logs/execution.log;
ssh -o StrictHostKeyChecking=accept-new $node " cd $basedir/build/install/library;  \
./smartrun.sh bftsmart.demo.$appServer $id $valSize $skiplistSize false >> $basedir/logs/replica$id.txt" &
