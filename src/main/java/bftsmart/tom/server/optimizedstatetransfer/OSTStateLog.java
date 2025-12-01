/**
Copyright (c) 2007-2013 Alysson Bessani, Eduardo Alchieri, Paulo Sousa, and the authors indicated in the @author tags

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
*/
package bftsmart.tom.server.optimizedstatetransfer;

import bftsmart.statemanagement.optimizedstatetransfer.OSTSMMessage;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.clustered.Cluster;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.clustered.SVCSkipList;
import bftsmart.tom.server.defaultservices.CommandsInfo;
import bftsmart.tom.server.defaultservices.StateLog;
import java.util.ArrayList;
import java.util.Arrays;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * This classes serves as a log for the state associated with the last version of the skiplist, and the message
 * batches received since the same version until the present. The state associated with the last
 * version together with all the batches of messages received so far, comprises this replica
 * current state
 * 
 * @author Eliã Batista
 */
public class OSTStateLog extends StateLog {

    private Logger logger = LoggerFactory.getLogger(this.getClass());
    private int id;
    private int lastVersion;
    private int byzCorruptions = 0;

    public OSTStateLog(int id, int ckperiod) {
        super(id, ckperiod);
        this.id = id;
        this.lastVersion = 0;
    }

    public void updateVersion(int version, int lastCID) {
        logger.info("Registering version {} with CID {} ", version, lastCID);
        this.lastVersion = version;
        newCheckpoint(null, null, lastCID);
    }

    public OSTApplicationState getApplicationState(SVCSkipList replicaState, int numServers, OSTSMMessage msg, boolean byz) {
        int cid = msg.getCID();
    	logger.info("CID requested: " + cid + ". Last checkpoint: " + getLastCheckpointCID() + ". Last CID: " + getLastCID());
        CommandsInfo[] batches = null;
        int version = lastVersion-1;
        if (version < 0) version = replicaState.getCurrentVersion();

        ArrayList<Cluster> clusters;

        if (
            (cid >= getLastCheckpointCID() && cid <= getLastCID()) ||
            (msg.getInvalidClusters() != null && msg.getInvalidClusters().size() > 0)
        ) {
            
    	    logger.info("Constructing ApplicationState up until CID " + cid);

            int size = cid - getLastCheckpointCID() ;
            int total = replicaState.getTotalClusters(version);

            if (size > 0) {
                batches = new CommandsInfo[size];

                for (int i = 0; i < size; i++)
                    batches[i] = getMessageBatches()[i];
            }

            if(msg.getInvalidClusters() != null && msg.getInvalidClusters().size() > 0){
                version = msg.getVersion();
                logger.info("Cluster refetch request received: " + msg.getInvalidClusters().size() + " invalid clusters for version " + version);
                
                clusters = replicaState.getClusters(version, -1, -1, msg.getInvalidClusters());
                // if(byzCorruptions < 1){
                //     logger.info("Gonna corrupt clusters: " + byzCorruptions);
                //     for(Cluster c : clusters) c.corrupt();
                //     byzCorruptions++;
                // }
                // for(Cluster c : clusters){
                //     logger.info("trusted root hash for cluster " + c.getIndex() + " is " + Arrays.toString(c.getTrustedRootHash()));
                // }
            }
            else {
                logger.info("Total clusters: " + total + " for version " + (version));
                int myid = id;
                if(myid > msg.getSender()) {
                    myid--;
                }
                int rangeStart = (total / numServers) * myid;
                int rangeEnd = (myid == numServers - 1) ? total - 1 : rangeStart + (total / numServers) - 1;

                clusters = replicaState.getClusters(version, rangeStart, rangeEnd, null);
            }

            //if(byz) clusters.get(0).corrupt();

            return new OSTApplicationState(
                batches, 
                getLastCheckpointCID(), 
                cid,
                id, 
                getLastReplies(), 
                getLastRepliesHash(), 
                clusters, 
                version, 
                replicaState.size(version),
                total
            );

        }
        else return null;
    }

}
