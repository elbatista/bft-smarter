/**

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

import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.TreeMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import bftsmart.clientsmanagement.ClientsManager;
import bftsmart.reconfiguration.ServerViewController;
import bftsmart.reconfiguration.util.TOMConfiguration;
import bftsmart.statemanagement.ApplicationState;
import bftsmart.statemanagement.StateManager;
import bftsmart.statemanagement.optimizedstatetransfer.OSTSMMessage;
import bftsmart.statemanagement.optimizedstatetransfer.OSTStateManager;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.basic.Node;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.clustered.Cluster;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.clustered.SVCSkipList;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.selfvalidated.SVNode;
import bftsmart.tom.MessageContext;
import bftsmart.tom.ReplicaContext;
import bftsmart.tom.core.messages.TOMMessage;
import bftsmart.tom.server.Recoverable;
import bftsmart.tom.server.SingleExecutable;
import bftsmart.tom.server.defaultservices.CommandsInfo;
import bftsmart.tom.server.defaultservices.StateLog;
import bftsmart.tom.util.Storage;
import bftsmart.tom.util.TOMUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


/**
 * This class provides an optimized state management and transfer protocol using a self-validated clustered skiplist with the interface
 * 'SingleExecutable'.
 * @author Eliã Batista
 */
public abstract class OSTSingleRecoverable implements Recoverable, SingleExecutable {

    // this is the skiplist that will be used to store the state
    private SVCSkipList replicaState;

    private Logger logger = LoggerFactory.getLogger(this.getClass());

    protected ReplicaContext replicaContext;
    private TOMConfiguration config;
    private ServerViewController controller;
    private int checkpointPeriod, valueSize, skiplistSize;
    private boolean populateState;

    private ReentrantLock logLock = new ReentrantLock();
    private ReentrantLock stateLock = new ReentrantLock();

    private OSTStateLog log;
    private List<byte[]> commands = new ArrayList<>();

    private List<byte[]> replies = new ArrayList<>();
    private List<MessageContext> msgContexts = new ArrayList<>();
    
    private StateManager stateManager;

    private ClientsManager clientsManager;
    
    public OSTSingleRecoverable(int valueSize, int skiplistSize, boolean populateState) {
        this.valueSize = valueSize;
        this.skiplistSize = skiplistSize;
        this.populateState = populateState;
    }
    
    @Override
    public byte[] executeOrdered(byte[] command, MessageContext msgCtx) {
        
        return executeOrdered(command, msgCtx, false);
        
    }
    
    private byte[] executeOrdered(byte[] command, MessageContext msgCtx, boolean noop) {
        
        int cid = msgCtx.getConsensusId();
        
        byte[] reply = null;
            
        if (!noop) {
            stateLock.lock();
            reply = appExecuteOrdered(command, msgCtx);
            stateLock.unlock();
        }
        
        commands.add(command);
        msgContexts.add(msgCtx);
        replies.add(reply);
        
        if(msgCtx.isLastInBatch()) {
            saveReplies(commands.toArray(new byte[0][]), msgContexts.toArray(new MessageContext[0]), replies.toArray(new byte[0][]), cid);
	        if ((cid > 0) && ((cid % checkpointPeriod) == 0)) {

	            logger.debug("Creating new version for consensus " + cid);
                // byte [] hash = null;
	            stateLock.lock();
                replicaState.computeHashes();
                // hash = replicaState.getHead().getHash();
                replicaState.increaseVersion();
                int v = replicaState.getCurrentVersion();
	            stateLock.unlock();
	            saveState(cid, v);

	        } else {
	            saveCommands(commands.toArray(new byte[0][]), msgContexts.toArray(new MessageContext[0]));
	        }
			getStateManager().setLastCID(cid);
	        commands = new ArrayList<>();
            msgContexts = new ArrayList<>();
            replies = new ArrayList<>();
        }
        return reply;
    }
    
    private OSTStateLog getLog() {
       	initLog();
    	return log;
    }
    
    private void saveState(int lastCID, int version) {
        OSTStateLog thisLog = getLog();

        logLock.lock();

        logger.debug("Saving state of CID " + lastCID);

        thisLog.updateVersion(version, lastCID);
        thisLog.setLastCID(-1);
        thisLog.setLastCheckpointCID(lastCID);

        logLock.unlock();

        logger.debug("Finished saving state of CID " + lastCID);
    }

    private void saveCommands(byte[][] commands, MessageContext[] msgCtx) {
        
        if (commands.length != msgCtx.length) {
            logger.debug("----SIZE OF COMMANDS AND MESSAGE CONTEXTS IS DIFFERENT----");
            logger.debug("----COMMANDS: " + commands.length + ", CONTEXTS: " + msgCtx.length + " ----");
        }
        logLock.lock();

        int cid = msgCtx[0].getConsensusId();
        int batchStart = 0;
        for (int i = 0; i <= msgCtx.length; i++) {
            if (i == msgCtx.length) { // the batch command contains only one command or it is the last position of the array
                byte[][] batch = Arrays.copyOfRange(commands, batchStart, i);
                MessageContext[] batchMsgCtx = Arrays.copyOfRange(msgCtx, batchStart, i);
                log.addMessageBatch(batch, batchMsgCtx, cid);
            } else {
                if (msgCtx[i].getConsensusId() > cid) { // saves commands when the CID changes or when it is the last batch
                    byte[][] batch = Arrays.copyOfRange(commands, batchStart, i);
                    MessageContext[] batchMsgCtx = Arrays.copyOfRange(msgCtx, batchStart, i);
                    log.addMessageBatch(batch, batchMsgCtx, cid);
                    cid = msgCtx[i].getConsensusId();
                    batchStart = i;
                }
            }
        }
        
        logLock.unlock();
    }

    @Override
    public ApplicationState getState(int cid, boolean sendState) {
        throw new UnsupportedOperationException("Not supported. OSTSingleRecoverable should be used with getState(int cid, boolean sendState, int sender) instead.");
    }

    public ApplicationState getState(int cid, boolean sendState, int sender, OSTSMMessage msg) {
        logLock.lock();

        if(msg != null && msg.getInvalidClusters() != null && msg.getInvalidClusters().size() > 0) {
            ApplicationState ret = getLog().getApplicationState(cid, replicaState, config.getN()-1, sender, msg, false);
            logLock.unlock();
            return ret;
        }

        logger.info("Received getState request for CID " + cid);

        boolean byz = config.getByantineReplica() == controller.getStaticConf().getProcessId();

        ApplicationState ret = (cid > -1 ? getLog().getApplicationState(cid, replicaState, config.getN()-1, sender, msg, byz) : new OSTApplicationState());

        // Only will send a state if I have a proof for the last logged decision/consensus
        //TODO: I should always make sure to have a log with proofs, since this is a result
        // of not storing anything after a checkpoint and before logging more requests        
        if (ret == null || (config.isBFT() && ret.getCertifiedDecision(this.controller) == null)) ret = new OSTApplicationState();

        logger.info("Getting log until CID " + cid + ", null: " + (ret == null));
        logLock.unlock();
        return ret;
    }
    
    @Override
    public int setState(ApplicationState recvState) {
        int lastCID = -1;
        if (recvState instanceof OSTApplicationState) {
            
            OSTApplicationState state = (OSTApplicationState) recvState;
            
            logger.info("Last CID in state: " + state.getLastCID());
            
            logLock.lock();
            initLog();
            log.update(state);
            logLock.unlock();
            
            int lastCheckpointCID = state.getLastCheckpointCID();
            
            lastCID = state.getLastCID();

            logger.debug("I'm going to update myself from CID "
                    + lastCheckpointCID + " to CID " + lastCID);

            stateLock.lock();

            // app state was already installed on the skiplist in the OST state manager
            // installSnapshot(state.getState());

            // Sets the reply store
            if (controller.getStaticConf().useReadOnlyRequests()) {
                if (state.getLastReplies().size() == 0) {
                    logger.warn("(OSTSingleRecoverable.setState): There are no replies to add to replica state");
                }
                // Give the last replies from received state to the clientManager, re-send in case a client waits for it
                if (clientsManager != null) {
                    clientsManager.manageLastReplyOfEachClientAfterRecovery(state.getLastReplies());
                } else {
                    logger.warn("(OSTSingleRecoverable.setState): client manager is null, cannot set last replies of clients");
                }
            }

            for (int cid = lastCheckpointCID + 1; cid <= lastCID; cid++) {
                try {
                    logger.debug("Processing and verifying batched requests for CID " + cid);

                    CommandsInfo cmdInfo = state.getMessageBatch(cid); 
                    byte[][] cmds = cmdInfo.commands; // take a batch
                    MessageContext[] msgCtxs = cmdInfo.msgCtx;
                    
                    if (cmds == null || msgCtxs == null || msgCtxs[0].isNoOp()) {
                        continue;
                    }
                    
                    for(int i = 0; i < cmds.length; i++) {
                    	appExecuteOrdered(cmds[i], msgCtxs[i]);
                    }
                } catch (Exception e) {
                    logger.error("Failed to process and verify batched requests",e);
                    if (e instanceof ArrayIndexOutOfBoundsException) {
                        logger.info("Last checkpoint, last consensus ID (CID): " + state.getLastCheckpointCID());
                        logger.info("Last CID: " + state.getLastCID());
                        logger.info("number of messages expected to be in the batch: " + (state.getLastCID() - state.getLastCheckpointCID() + 1));
                        logger.info("number of messages in the batch: " + state.getMessageBatches().length);
                    }
                }
            }
            stateLock.unlock();

        }

        return lastCID;
    }

    @Override
    public void setReplicaContext(ReplicaContext replicaContext) {
        this.replicaContext = replicaContext;
        this.config = replicaContext.getStaticConfiguration();
        this.controller = replicaContext.getSVController();

        this.replicaState = new SVCSkipList( 
            config.getSVCSkipListProb(), 
            config.getSVCSkipListSeed(), 
            config.getSVCSkipListMaxV(), 
            config.getSVCSkipListClusterLevel()
        );

        if (log == null) {
            checkpointPeriod = config.getCheckpointPeriod();
            if (config.isToLog() && config.logToDisk()) {
                throw new RuntimeException("DiskStateLog not supported yet");
            } else {
                logger.info("Using OSTStateLog");
                log = new OSTStateLog(this.config.getProcessId(), checkpointPeriod);
            }
        }
        getStateManager().askCurrentConsensusId();
    }

    @Override
    public StateManager getStateManager() {
    	if(stateManager == null)
    		stateManager = new OSTStateManager();
    	return stateManager;
    }
	
    private void initLog() {
    	if(log == null) {
    		checkpointPeriod = config.getCheckpointPeriod();
            if(config.isToLog() && config.logToDisk()) 
                throw new RuntimeException("DiskStateLog not supported yet");
            else
            	log = new OSTStateLog(controller.getStaticConf().getProcessId(), checkpointPeriod);
    	}
    }

    private void saveReplies(byte[][] commands, MessageContext[] msgCtxs, byte[][] results,  int lastCID) {
        TOMMessage[] executedRequests = new TOMMessage[msgCtxs.length];
        for (int i = 0; i < msgCtxs.length; i++) {
            executedRequests[i] = getTOMMessage(controller.getStaticConf().getProcessId(), controller.getCurrentViewId(),
                    commands[i], msgCtxs[i], results[i]);
        }
        if (clientsManager != null) {
            // Signal clientsManager that requests have been executed
            clientsManager.requestsExecuted(executedRequests);
            this.saveReplies(clientsManager.getLastReplyOfEachClient(), lastCID);
        } else {
            logger.warn("clientManager is null, should never reach here!");
        }
    }

    private void saveReplies(TreeMap<Integer, TOMMessage> lastClientReplies, int lastCID) {
        StateLog thisLog = getLog();
        logger.debug("(TOMLayer.saveState) Saving reply store of CID " + lastCID);
        logLock.lock();
        thisLog.setLastReplies(lastClientReplies);
        for (TOMMessage m: lastClientReplies.values()) {
            if (m.getReqType() == null) {
                logger.warn("ReqType of a received request is NULL");
            }
        }
        byte[] lastRepliesHash = TOMUtil.computeHashOfCollection(lastClientReplies.values());
        this.log.setLastRepliesHash(lastRepliesHash);
        logLock.unlock();
    }


    public boolean rebuildAndValidateSkipList(ArrayList<Cluster> clusters, int version, int skipListSize) {
        Collections.sort(clusters, Comparator.comparingInt(Cluster::getIndex));
        int skipListHeight = clusters.get(0).getHeight();
        addSentinelsToLastCluster(clusters.get(clusters.size()-1), skipListHeight, version);
        rebuildSkipList(clusters, version, skipListHeight, skipListSize);
        
        // if( Arrays.equals(clusters.getFirst().getTrustedRootHash(), replicaState.getHead(version).getHash())) {
        //     logger.info("Skiplist is rebuilt and valid!!!!!!!!!!!!!");

        // }
        // else {
        //     logger.info("Skiplist is rebuilt but NOT valid!!!!!!!!!!!!!");
        // }
        return Arrays.equals(clusters.get(0).getTrustedRootHash(), replicaState.getHead(version).getHash());
    }
    
    private void addSentinelsToLastCluster(Cluster lastCluster, int skipListHeight, int version) {
        SVNode lastNode = lastCluster.getFirst();
        while(lastNode.getRight(version) != null) {
            lastNode = lastNode.getRight(version);
        }
        SVNode sentinel = new SVNode(Node.posInf, null, 0, version, lastCluster.getMaxVersions(), skipListHeight);
        lastNode.setRight(sentinel, version);
        sentinel.setLeft(lastNode, version);
        for(int i = 1; i <= skipListHeight; i++) {
            SVNode up = new SVNode(Node.posInf, null, i, version, lastCluster.getMaxVersions());
            up.setDown(sentinel, version);
            sentinel.setUp(up, version);
            sentinel = up;
        }
        lastCluster.linkSentinelsLastCluster(skipListHeight, lastNode.getRight(version), version);
    }

    private void rebuildSkipList(ArrayList<Cluster> clusters, int version, int skipListHeight, int skipListSize) {
        for(Cluster c : clusters) 
            c.updateAuxPointers(skipListHeight, version);

        // para cada cluster i
        for(int i = 0; i < clusters.size()-1; i++){

            // pega os ponteiros da direita
            SVNode auxPtrs[] = clusters.get(i).getAuxPointers();

            // percorre os nodes j nos ponteiros da direita
            for(int j = 0; j < auxPtrs.length; j++){

                // para cada node nos ponteiros do cluster a esquerda (indice j)
                SVNode left = auxPtrs[j];

                if (left == null) break;

                // pega o cluster ii a direita, ou o subsequente
                for (int ii = i+1; ii < clusters.size(); ii++){

                    // pega os ponteiros da esquerda do cluster ii
                    SVNode auxPtrsLeft[] = clusters.get(ii).getAuxPointersLeft();

                    // se o node no mesmo nivel j nos ponteiros da direita existe, linka os dois
                    // e sai do laco mais interno, senao vai para o proximo cluster da direita
                    if(auxPtrsLeft[j] != null){
                        left.setRight(auxPtrsLeft[j], version);
                        auxPtrsLeft[j].setLeft(left, version);
                        break;
                    }
                }
            }
        }
    
        SVNode head = clusters.get(0).getAuxPointersLeft()[clusters.get(0).getAuxPointersLeft().length-1];
        SVNode tail = clusters.get(clusters.size()-1).getAuxPointers()[clusters.get(clusters.size()-1).getAuxPointers().length-1];
        
        replicaState = new SVCSkipList(
            config.getSVCSkipListProb(), 
            config.getSVCSkipListSeed(), 
            config.getSVCSkipListMaxV(), 
            config.getSVCSkipListClusterLevel(),
            head, tail, version, skipListHeight, skipListSize
        );
        replicaState.computeHashes();
    }
    /**
     * Set the ClientManager object
     *
     * @param clientsManager client manager
     */
    public void setClientsManager(ClientsManager clientsManager) {
        this.clientsManager = clientsManager;
    }

    @Override
    public byte[] executeUnordered(byte[] command, MessageContext msgCtx) {
        return appExecuteUnordered(command, msgCtx);
    }
    
    @Override
    public void Op(int CID, byte[] requests, MessageContext msgCtx) {
        //Requests are logged within 'executeOrdered(...)' instead of in this method.
    }

    @Override
    public void noOp(int CID, byte[][] operations, MessageContext[] msgCtx) {
         
        for (int i = 0; i < msgCtx.length; i++) {
            executeOrdered(operations[i], msgCtx[i], true);
        }
    }
    
    
    /**
     * Execute a batch of ordered requests
     * 
     * @param command The ordered request
     * @param msgCtx The context associated to each request
     * 
     * @return the reply for the request issued by the client
     */
    public abstract byte[] appExecuteOrdered(byte[] command, MessageContext msgCtx);
    
    /**
     * Execute an unordered request
     * 
     * @param command The unordered request
     * @param msgCtx The context associated to the request
     * 
     * @return the reply for the request issued by the client
     */
    public abstract byte[] appExecuteUnordered(byte[] command, MessageContext msgCtx);


    // Methods bellow expose an interface to the application level to access the state (the skiplist)
    public byte[] put(int key, byte[] value) {
        stateLock.lock();

        // TODO:
        // corrigir aqui quando solucionar o bug 
        // dos checkpoints / versoes
        // int ret = replicaState.insert(key, value);
        byte[] valueret = replicaState.find(key);
        stateLock.unlock();
        return valueret;
    }

    public byte[] get(int key){
        stateLock.lock();
        byte[] value = replicaState.find(key);
        stateLock.unlock();
        return value;
    }

    public void remove(int key) {
        stateLock.lock();
        replicaState.logicalDelete(key);
        stateLock.unlock();
    }

    public int size() {
        stateLock.lock();
        int size = replicaState.size();
        stateLock.unlock();
        // replicaState.printVertical();
        return size;
    }

    public void initReplicaState(){

        if(!populateState) return;

        Random rand = new Random(config.getSVCSkipListSeed());

        logger.info("Populating replica state (SkipList)");

        long ini = System.currentTimeMillis();
        for (int i = 0; i < skiplistSize; i++){
            replicaState.insert(i, Storage.generateRandValue(rand, valueSize));
        }

        logger.info("Done populating replica state. Took " + (System.currentTimeMillis() - ini) );
        logger.info("There are " + replicaState.size() + " elements of " + valueSize + " bytes each");
        logger.info("Total Size: " + Storage.convertBytes(replicaState.size() * valueSize));
        logger.info("Curr Version: " + replicaState.getCurrentVersion());
        logger.info("Skiplist height: " + replicaState.getHeight());
        logger.info("Cluster level: " + config.getSVCSkipListClusterLevel());
        logger.info("Total clusters in curr version: " + replicaState.getTotalClusters());
        
        try {
            PrintWriter printerOut = new PrintWriter("/home/elia/bft-smarter/files/InitStateRep"+controller.getStaticConf().getProcessId());
            printerOut.println("State size: " + replicaState.size());
            printerOut.flush();
            printerOut.close();
        } catch (Exception ex) {
            ex.printStackTrace();
        }

    }

}
