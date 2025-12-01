#!/bin/bash

if [ "$#" -lt 3 ]; then 
    echo  "Usage: $0 <cluster level> <value size (KB)> <#replicas>"
    exit 0; 
fi

# SKIPLIST
appServer="map.optimizedstatetransfer.MapServer"
appClient="map.optimizedstatetransfer.MapClient"

if [ "$#" -gt 9 ]; then 
    # BASELINE (DEFAULT)
    appServer="map.MapServer"
    appClient="map.MapClient"
fi

basedir=~/bft-smarter
clevel=$1
valSize=$2
replicas=$3
exp=$4
skiplistSize=$5
byz=-1
numByz=0
if [ "${8:- -1}" -gt -1 ]; then
  byz=0
  numByz=1
fi
firstNode=$6
lastNode=80
clientOperations=5000
numClients=$7
clisPerNode=$(($numClients / 20))
clients=$numClients
doRecover=1
repToKill=1
killTime=55
populateOnServer=true
populateOnClient=false
popClients=50
dssize="10mb"
wload="read-most"
sysUsageMonitor="false"
justCpyResults=false

if [ "$skiplistSize" == "0" ]; then
    dssize="0mb"
fi
if [ "$skiplistSize" == "10250" ]; then
    dssize="10mb"
fi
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
if [ "$skiplistSize" == "2097152" ]; then
    dssize="2gb"
fi
if [ "$skiplistSize" == "3145728" ]; then
    dssize="3gb"
fi
if [ "$skiplistSize" == "4194304" ]; then
    dssize="4gb"
fi
if [ "$skiplistSize" == "5240000" ]; then
    dssize="5gb"
fi

if [ "$justCpyResults" != true ]; then

rm -rf $basedir/logs $basedir/files $basedir/results;
mkdir $basedir/logs; mkdir $basedir/logs/clients;  mkdir $basedir/results; mkdir $basedir/files;

echo "--------------------------------------------------------------------------" >> $basedir/logs/execution.log;
echo "started experiment on" $(date) >> $basedir/logs/execution.log;
echo "num replicas=$replicas; value size=$valSize KB; cluster level=$clevel" >> $basedir/logs/execution.log;
echo "clientOperations=$clientOperations; numClients=$numClients; clisPerNode=$clisPerNode; wload=$wload" >> $basedir/logs/execution.log;
echo "skiplist size=$skiplistSize; data structure size=$dssize; checkpointPeriod=$9 " >> $basedir/logs/execution.log;
echo "firstNode=$firstNode; lastNode=$lastNode" >> $basedir/logs/execution.log;
echo "doRecover=$doRecover; repToKill=$repToKill; killTime=$killTime " >> $basedir/logs/execution.log;
echo "populateOnServer=$populateOnServer; populateOnClient=$populateOnClient; popClients=$popClients" >> $basedir/logs/execution.log;
echo "byz=$byz; byz replica=$8; numByz=$numByz " >> $basedir/logs/execution.log;
echo "appServer=$appServer; appClient=$appClient; sysUsageMonitor=$sysUsageMonitor" >> $basedir/logs/execution.log;

if [ $exp -gt 0 ]; then
    echo "exp # $exp;" >> $basedir/logs/execution.log;
fi
echo "--------------------------------------------------------------------------" >> $basedir/logs/execution.log;

for i in $(seq 0 $(($replicas-1))); do 
    n=$(($firstNode+$i));
    echo "starting replica $i on node$n" >> $basedir/logs/execution.log;

    run_script="./smartrun.sh"
    ssh -o StrictHostKeyChecking=accept-new node$n "source ~/.bashrc; cd $basedir/build/install/library;  \
    $run_script bftsmart.demo.$appServer $i $valSize $skiplistSize $populateOnServer $clevel $sysUsageMonitor >> $basedir/logs/replica$i.txt 2>&1" & sleep .5
  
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
CLIENT_COUNTER=0   # <- contador global de clientes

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
        ./smartrun.sh bftsmart.demo.$appClient $CURRENT_PROC_ID $clientOperations $valSize $skiplistSize false $numClients $wload > $basedir/logs/clients/client$CURRENT_PROC_ID.txt 2>&1" & #sleep .05
        
        ((CURRENT_PROC_ID++))
        ((CLIENT_COUNTER++))

        # Sleep de 100ms a cada 20 clientes
        if (( CLIENT_COUNTER % 20 == 0 )); then
            sleep 0.1
        fi
    done
    # sleep 0.1
    lastNode=$((START_NODE + server_index))
done

echo "waiting for clients to finish" >> $basedir/logs/execution.log;

echo go! > $basedir/files/allCliInit

if [ "$doRecover" -eq 1 ]; then 
    n=$(($firstNode+$repToKill))
    ./runscripts/recover.sh node$n $repToKill $basedir $appServer $valSize $skiplistSize $clevel $killTime $sysUsageMonitor &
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

fi

echo "experiment finished at " $(date)  >> $basedir/logs/execution.log;

expdir="$basedir/experiments/$wload";

if [ "$appServer" == "map.MapServer" ]; then
    expdir="$expdir/baseline"
fi

if [ "$appServer" == "map.durability.MapServer" ]; then
    expdir="$expdir/durability"
fi

if [ $byz -ge 0 ]; then
    expdir="$expdir/byz/behave$byz/numByz$numByz"
fi

expdir="$expdir/$(($replicas))Replicas/ds$dssize/cl$clevel/vs$valSize/$clients-cli/ckPer$9";

if [ $exp -gt 0 ]; then
    expdir="$expdir/exp#$exp";
fi

mkdir -p $expdir/config

echo "moving data to" $expdir >> $basedir/logs/execution.log;
cp -r $basedir/logs $expdir/
cp $basedir/executor.log $expdir/logs
cp -r $basedir/files $expdir/
cp -r $basedir/runscripts $expdir/
cp -r $basedir/results $expdir/
cp    $basedir/config/*.conf* $expdir/config/
rm -rf $basedir/build/install/library/files;
rm $basedir/executor.log

echo done. exiting  >> $basedir/logs/execution.log;
