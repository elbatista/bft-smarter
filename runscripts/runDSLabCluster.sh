#!/bin/bash

if [ "$#" -lt 3 ]; then 
    echo  "Usage: $0 <cluster level> <value size (KB)> <#replicas>"
    exit 0; 
fi

# BASELINE (DEFAULT)
appServer="map.MapServer"
appClient="map.MapClient"

# SKIPLIST
appServer="map.optimizedstatetransfer.MapServer"
appClient="map.optimizedstatetransfer.MapClient"

# DURABILITY
# appServer="map.durability.MapServer" 
# appClient="map.MapClient" 

basedir=~/bft-smarter
clevel=$1
valSize=$2
replicas=$3
exp=$4
skiplistSize=$5
# iniNode=70
# lastNode=$iniNode
# iniPort=50000
byz=-1
firstNode=62
lastNode=80
clientOperations=30000
numClients=100
clisPerNode=10
clients=$numClients
doRecover=1
repToKill=1
populateOnServer=true
populateOnClient=false
popClients=50

rm -rf $basedir/logs $basedir/files $basedir/results;
mkdir $basedir/logs;  mkdir $basedir/results; mkdir $basedir/files;

echo "--------------------------------------------------------------------------" >> $basedir/logs/execution.log;
echo "started experiment on" $(date) >> $basedir/logs/execution.log;
echo "num replicas=$replicas; value size=$valSize KB; cluster level=$clevel" >> $basedir/logs/execution.log;
echo "skiplist size=$skiplistSize" >> $basedir/logs/execution.log;

if [ $exp -gt 0 ]; then
    echo "exp # $exp;" >> $basedir/logs/execution.log;
fi
echo "--------------------------------------------------------------------------" >> $basedir/logs/execution.log;

for i in $(seq 0 $(($replicas-1))); do 
    n=$(($firstNode+$i));
    echo "starting replica $i on node$n" >> $basedir/logs/execution.log;
    ssh -o StrictHostKeyChecking=accept-new node$n "source ~/.bashrc; cd $basedir/build/install/library;  \
    ./smartrun.sh bftsmart.demo.$appServer $i $valSize $skiplistSize $populateOnServer $clevel >> $basedir/logs/replica$i.txt" & sleep .1

    lastServer=$n;
done

while :
do
    SEARCH_STRING="Ready"
    SEARCH_DIR=$basedir/logs  # or any directory you want
    MATCHING_FILES=$(grep -rl "$SEARCH_STRING" "$SEARCH_DIR" | wc -l)
    if [[ "$MATCHING_FILES" -eq "$replicas" ]]; then
        break;
        echo "All replicas ready" >> $basedir/logs/execution.log;
    fi

    sleep 1;
done

if [ "$populateOnClient" == "true" ]; then
    clientNode=$(($lastServer + 1))
    SERVER="node92"
    echo "Starting populate clients in $SERVER" >> $basedir/logs/execution.log;

    for ((i=0; i<popClients; i++)); do
        clientId=$((1000 + i))
        logFile="$basedir/logs/populateClient$((i + 1)).txt"

        if [ $i -lt $((popClients - 1)) ]; then
            # Executa em background
            ssh -o StrictHostKeyChecking=accept-new $SERVER "source ~/.bashrc; cd $basedir/build/install/library; \
            ./smartrun.sh bftsmart.demo.$appClient $clientId $clientOperations $valSize $skiplistSize $populateOnClient $popClients > $logFile" &
        else
            # Último processo em foreground para manter sincronismo
            ssh -o StrictHostKeyChecking=accept-new $SERVER "source ~/.bashrc; cd $basedir/build/install/library; \
            ./smartrun.sh bftsmart.demo.$appClient $clientId $clientOperations $valSize $skiplistSize $populateOnClient $popClients > $logFile"
        fi
    done

    echo "Finished populate clients in $SERVER" >> $basedir/logs/execution.log;
    ssh -o StrictHostKeyChecking=accept-new $SERVER "killall -9 java"
fi

clientNode=$(($lastServer+1));

TOTAL_PROCS=$numClients
PROCS_PER_SERVER=$clisPerNode
START_NODE=$clientNode
START_PROC_ID=1001
# Cálculo do número de servidores necessários
NUM_SERVERS=$(( (TOTAL_PROCS + PROCS_PER_SERVER - 1) / PROCS_PER_SERVER ))
CURRENT_PROC_ID=$START_PROC_ID
for ((server_index=0; server_index<NUM_SERVERS; server_index++)); do
    SERVER="node$((START_NODE + server_index))"
    echo "Starting $PROCS_PER_SERVER clients in $SERVER" >> $basedir/logs/execution.log;
    for ((i=0; i<PROCS_PER_SERVER && CURRENT_PROC_ID < START_PROC_ID + TOTAL_PROCS; i++)); do
        ssh -o StrictHostKeyChecking=accept-new $SERVER "source ~/.bashrc; cd $basedir/build/install/library; \
        ./smartrun.sh bftsmart.demo.$appClient $CURRENT_PROC_ID $clientOperations $valSize $skiplistSize false $numClients > $basedir/logs/client$CURRENT_PROC_ID.txt" & #sleep .05
        ((CURRENT_PROC_ID++))
    done
    lastNode=$((START_NODE + server_index))
    sleep 0.1
done

echo "waiting for clients to finish" >> $basedir/logs/execution.log;

if [ "$doRecover" -eq 1 ]; then 
    n=$(($firstNode+$repToKill))
    ./runscripts/recover.sh node$n $repToKill $basedir $appServer $valSize $skiplistSize $clevel &
fi

while :
do
    SEARCH_STRING="MapSize"
    SEARCH_DIR=$basedir/logs  # or any directory you want
    MATCHING_FILES=$(grep -rl "$SEARCH_STRING" "$SEARCH_DIR" | wc -l)
    if [[ "$MATCHING_FILES" -eq "$numClients" ]]; then
        break;
    fi
    sleep 1;
done

echo "All clients done" >> $basedir/logs/execution.log;
./runscripts/killAll.sh $firstNode $lastNode >> $basedir/logs/execution.log;

echo "experiment finished at " $(date)  >> $basedir/logs/execution.log;

expdir="$basedir/experiments";

if [ "$appServer" == "map.MapServer" ]; then
    expdir="$expdir/baseline"
fi

if [ "$appServer" == "map.durability.MapServer" ]; then
    expdir="$expdir/durability"
fi

if [ $byz -ge 0 ]; then
    expdir="$expdir/byz/behave$byz"
fi

# 10250 - 10mb
# 102400 - 100mb
# 512000 - 500mb
# 1050000 - 1gb
# 1570000 - 1.5gb

dssize="10mb"

if [ "$skiplistSize" == "102400" ]; then
    dssize="100mb"
fi
if [ "$skiplistSize" == "512000" ]; then
    dssize="500mb"
fi
if [ "$skiplistSize" == "1050000" ]; then
    dssize="1gb"
fi
if [ "$skiplistSize" == "1570000" ]; then
    dssize="1.5gb"
fi

expdir="$expdir/$(($replicas))Replicas/ds$dssize/cl$clevel/vs$valSize/$clients-cli";

if [ $exp -gt 0 ]; then
    expdir="$expdir/exp#$exp";
fi

mkdir -p $expdir/config
echo "moving data to" $expdir >> $basedir/logs/execution.log;
cp -r $basedir/logs $expdir/
cp -r $basedir/files $expdir/
cp -r $basedir/results $expdir/
cp    $basedir/config/*.conf* $expdir/config/
rm -rf $basedir/build/install/library/files;

echo done. exiting  >> $basedir/logs/execution.log;
