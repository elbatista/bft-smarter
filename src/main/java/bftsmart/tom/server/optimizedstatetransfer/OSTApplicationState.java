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

import java.util.ArrayList;
import java.util.TreeMap;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.clustered.Cluster;
import bftsmart.tom.core.messages.TOMMessage;
import bftsmart.tom.server.defaultservices.CommandsInfo;
import bftsmart.tom.server.defaultservices.DefaultApplicationState;

/**
 * This class represents a state transfered from a replica to another. The clusters associated
 * with the last version of the skiplist, and the message batches received since the same version
 * comprises the sender's current state
 * 
 * @author Eliã Batista
 */
public class OSTApplicationState extends DefaultApplicationState {

    private transient ArrayList<Cluster> clusters;
    private transient int version;
    private transient int skipListSize;

    public OSTApplicationState(){
        super();
        clusters = new ArrayList<>();
        version = -1;
        skipListSize = -1;
    }

    public OSTApplicationState(CommandsInfo[] messageBatches, int lastCheckpointCID, int lastCID, byte[] stateHash, int pid, 
    TreeMap<Integer, TOMMessage> lastReplies, byte[] lastRepliesHash, ArrayList<Cluster> clusters, int version, int skipListSize) {
        super(messageBatches, lastCheckpointCID, lastCID, null, stateHash, pid, lastReplies, lastRepliesHash);
        this.clusters = clusters;
        this.version = version;
        this.skipListSize = skipListSize;
    }

    public ArrayList<Cluster> getClusters() {
        if (clusters == null) {
            clusters = new ArrayList<Cluster>();
        }
        return clusters;
    }

    public int getVersion() {
        return version;
    }

    public int getSkipListSize() {
        return skipListSize;
    }

}
