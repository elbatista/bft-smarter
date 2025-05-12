#!/bin/bash

if [ "$#" -lt 3 ]; then 
    echo  "Usage: $0 <cluster level> <value size (KB)> <#replicas>"
    exit 0; 
fi

appServer="map.MapServer"
appClient="map.MapClient"
basedir=~/bft-smarter;
clevel=$1;
valSize=$2
replicas=$3
exp=$4
skiplistSize=$5
iniNode=70
lastNode=$iniNode
# iniPort=50000
byz=-1
firstNode=65
lastNode=80
clientOperations=100000
numClients=1
clisPerNode=1
clients=$numClients
doRecover=1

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

# ./runscripts/killAll.sh $firstNode $lastNode >> $basedir/logs/execution.log;


# cd $basedir;
# echo compiling source code >> $basedir/logs/execution.log;
# ant clean; ant;

# sleep 1;

# echo "#id ip port" > $basedir/config/hosts.config;

# for i in $(seq 0 $(($replicas-1))); do 
#     # echo $i; 
#     node=$(($iniNode+$i));
#     echo "$i 192.168.3.$node $iniPort" >> $basedir/config/hosts.config;
#     iniPort=$(($iniPort+10));
# done

for i in $(seq 0 $(($replicas-1))); do 
    n=$(($firstNode+$i));
    echo "starting replica $i on node$n" >> $basedir/logs/execution.log;
    ssh -o StrictHostKeyChecking=accept-new node$n "source ~/.bashrc; cd $basedir/build/install/library;  \
    ./smartrun.sh bftsmart.demo.$appServer $i $valSize $skiplistSize >> $basedir/logs/replica$i.txt" & sleep .5
    
    if [ "$i" -eq 1 ]; then 
    if [ "$doRecover" -eq 1 ]; then 
        ./runscripts/recover.sh node$n $i $basedir $appServer &
    fi
    fi

    lastServer=$n;
done


while :
do
    inistatefiles=`find $basedir/files -name 'InitStateRep*' | wc -l` #Count files and store in a variable
    # if [ "$inistatefiles" -ge $replicas ]; then break; fi

    SEARCH_STRING="Ready"
    SEARCH_DIR=$basedir/logs  # or any directory you want
    MATCHING_FILES=$(grep -rl "$SEARCH_STRING" "$SEARCH_DIR" | wc -l)
    if [[ "$MATCHING_FILES" -eq "$replicas" ]]; then
        break;
    fi

    sleep 1;
done

echo "All replicas initialized their state" >> $basedir/logs/execution.log;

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
        ./smartrun.sh bftsmart.demo.$appClient $CURRENT_PROC_ID $clientOperations $valSize $skiplistSize > $basedir/logs/client$CURRENT_PROC_ID.txt" & sleep .05
        ((CURRENT_PROC_ID++))
    done
    lastNode=$((START_NODE + server_index))
done

echo "waiting for clients to finish" >> $basedir/logs/execution.log;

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
if [ $byz -ge 0 ]; then
    expdir="$expdir/byz/behave$byz"
fi

expdir="$expdir/$(($replicas))Replicas/cl$clevel/$clients-cli";

if [ $exp -gt 0 ]; then
    expdir="$expdir/exp#$exp";
fi

mkdir -p $expdir/config
echo "moving data to" $expdir >> $basedir/logs/execution.log;
cp -r $basedir/logs $expdir/
cp -r $basedir/files $expdir/
cp -r $basedir/results $expdir/
cp    $basedir/config/*.conf* $expdir/config/




echo done. exiting  >> $basedir/logs/execution.log;
