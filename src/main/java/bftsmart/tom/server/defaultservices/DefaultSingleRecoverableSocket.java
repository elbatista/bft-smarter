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
package bftsmart.tom.server.defaultservices;

import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeMap;
import java.util.concurrent.locks.ReentrantLock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import bftsmart.clientsmanagement.ClientsManager;
import bftsmart.reconfiguration.ServerViewController;
import bftsmart.reconfiguration.util.TOMConfiguration;
import bftsmart.statemanagement.ApplicationState;
import bftsmart.statemanagement.StateManager;
import bftsmart.statemanagement.standard.StandardStateManagerSocket;
import bftsmart.tom.MessageContext;
import bftsmart.tom.ReplicaContext;
import bftsmart.tom.core.messages.TOMMessage;
import bftsmart.tom.server.Recoverable;
import bftsmart.tom.server.SingleExecutable;
import bftsmart.tom.util.TOMUtil;


/**
 * 
 * @author Elia
 */
public abstract class DefaultSingleRecoverableSocket implements Recoverable, SingleExecutable{


    private Logger logger = LoggerFactory.getLogger(this.getClass());

    protected ReplicaContext replicaContext;
    private TOMConfiguration config;
    private ServerViewController controller;
    private int checkpointPeriod;

    private ReentrantLock logLock = new ReentrantLock();
    private ReentrantLock hashLock = new ReentrantLock();
    private ReentrantLock stateLock = new ReentrantLock();
    
    private MessageDigest md;
        
    private LargeStateLog log;
    private List<byte[]> commands = new ArrayList<>();

    private List<byte[]> replies = new ArrayList<>();
    private List<MessageContext> msgContexts = new ArrayList<>();
    
    protected StateManager stateManager;

    private ClientsManager clientsManager;
    
    public DefaultSingleRecoverableSocket() {

        try {
            md = TOMUtil.getHashEngine();
        } catch (NoSuchAlgorithmException ex) {
            logger.error("Failed to get message digest engine", ex);
        }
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
	            // logger.info("Performing checkpoint for consensus " + cid);
                long ini = System.currentTimeMillis();
	            stateLock.lock();
	            List<byte[]> snapshot = getSnapshot();
                // logger.info("Time to getsnapshot on checkpoint: {}", System.currentTimeMillis() - ini);

	            stateLock.unlock();
                // ini = System.currentTimeMillis();
	            saveState(snapshot, cid);
                logger.info("Time to take checkpoint: {}", System.currentTimeMillis() - ini);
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
    
    // private final byte[] computeHash(byte[] data) {
    //     byte[] ret = null;
    //     hashLock.lock();
    //     ret = md.digest(data);
    //     hashLock.unlock();

    //     return ret;
    // }

    private final byte[] computeHash(List<byte[]> dataList) {
        List<byte[]> hashes = new ArrayList<>();
        
        hashLock.lock();
        try {
            for (byte[] data : dataList) {
                hashes.add(md.digest(data));
            }
        } finally {
            hashLock.unlock();
        }
    
        // Concat all hashes
        int totalLength = 0;
        for (byte[] hash : hashes) {
            totalLength += hash.length;
        }
    
        byte[] concatenatedHashes = new byte[totalLength];
        int offset = 0;
        for (byte[] hash : hashes) {
            System.arraycopy(hash, 0, concatenatedHashes, offset, hash.length);
            offset += hash.length;
        }
    
        // Calc final hash 
        hashLock.lock();
        try {
            return md.digest(concatenatedHashes);
        } finally {
            hashLock.unlock();
        }
    }
    
    
    private LargeStateLog getLog() {
       	initLog();
    	return log;
    }
    
    private void saveState(List<byte[]> snapshot, int lastCID) {
        LargeStateLog thisLog = getLog();

        logLock.lock();

        logger.debug("Saving state of CID " + lastCID);

        thisLog.newCheckpoint(snapshot, computeHash(snapshot), lastCID);
        thisLog.setLastCID(-1);
        thisLog.setLastCheckpointCID(lastCID);

        logLock.unlock();
        /*System.out.println("fiz checkpoint");
        System.out.println("tamanho do snapshot: " + snapshot.length);
        System.out.println("tamanho do log: " + thisLog.getMessageBatches().length);*/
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
        logLock.lock();
        ApplicationState ret = (cid > -1 ? getLog().getApplicationState(cid, sendState) : new DefaultApplicationState());

        // Only will send a state if I have a proof for the last logged decision/consensus
        //TODO: I should always make sure to have a log with proofs, since this is a result
        // of not storing anything after a checkpoint and before logging more requests        
        if (ret == null || (config.isBFT() && ret.getCertifiedDecision(this.controller) == null)) ret = new DefaultApplicationState();

        logger.info("Getting log until CID " + cid + ", null: " + (ret == null));
        logLock.unlock();
        return ret;
    }
    
    @Override
    public int setState(ApplicationState recvState) {
        int lastCID = -1;
        if (recvState instanceof LargeApplicationState) {
            
            LargeApplicationState state = (LargeApplicationState) recvState;
            
            logger.info("Last CID in state: " + state.getLastCID());
            
            long ini = System.currentTimeMillis();
            logLock.lock();
            initLog();
            log.update(state);
            logLock.unlock();

            int lastCheckpointCID = state.getLastCheckpointCID();
            
            lastCID = state.getLastCID();

            logger.debug("I'm going to update myself from CID "
                    + lastCheckpointCID + " to CID " + lastCID);

            stateLock.lock();
            installSnapshot(state.getState());
            logger.info("Update state log: {}", System.currentTimeMillis() - ini);

            // Sets the reply store
            if (controller.getStaticConf().useReadOnlyRequests()) {
                if (state.lastReplies.size() == 0) {
                    logger.warn("(DefaultSingleRecoverable.setState): There are no replies to add to replica state");
                }
                // Give the last replies from received state to the clientManager, re-send in case a client waits for it
                if (clientsManager != null) {
                    clientsManager.manageLastReplyOfEachClientAfterRecovery(state.lastReplies);
                } else {
                    logger.warn("(DefaultSingleRecoverable.setState): client manager is null, cannot set last replies of clients");
                }
            }

            ini = System.currentTimeMillis();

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
            logger.info("Execute the log: {}", System.currentTimeMillis() - ini);

        }

        return lastCID;
    }

    @Override
    public void setReplicaContext(ReplicaContext replicaContext) {
        this.replicaContext = replicaContext;
        this.config = replicaContext.getStaticConfiguration();
        this.controller = replicaContext.getSVController();

        if (log == null) {
            checkpointPeriod = config.getCheckpointPeriod();
            List<byte[]> state = getSnapshot();
            if (config.isToLog() && config.logToDisk()) {
                // int replicaId = config.getProcessId();
                // boolean isToLog = config.isToLog();
                // boolean syncLog = config.isToWriteSyncLog();
                // boolean syncCkp = config.isToWriteSyncCkp();
                // log = new DiskStateLog(replicaId, state, computeHash(state), isToLog, syncLog, syncCkp);

                // ApplicationState storedState = ((DiskStateLog) log).loadDurableState();
                // if (storedState.getLastCID() > 0) {
                //     setState(storedState);
                //     getStateManager().setLastCID(storedState.getLastCID());
                // }
                logger.error("DiskStateLog not supported for " + this.getClass().getName());
            } else {
                log = new LargeStateLog(this.config.getProcessId(), checkpointPeriod, state, computeHash(state));
            }
        }
        getStateManager().askCurrentConsensusId();
    }



    public StateManager getStateManager() {
    	if(stateManager == null)
    		stateManager = new StandardStateManagerSocket();
    	return stateManager;
    }


    private void initLog() {
    	if(log == null) {
    		checkpointPeriod = config.getCheckpointPeriod();
            List<byte[]> state = getSnapshot();
            if(config.isToLog() && config.logToDisk()) {
            	// int replicaId = config.getProcessId();
            	// boolean isToLog = config.isToLog();
            	// boolean syncLog = config.isToWriteSyncLog();
            	// boolean syncCkp = config.isToWriteSyncCkp();
            	// log = new DiskStateLog(replicaId, state, computeHash(state), isToLog, syncLog, syncCkp);
                logger.error("DiskStateLog not supported for " + this.getClass().getName());
            } else
            	log = new LargeStateLog(controller.getStaticConf().getProcessId(), checkpointPeriod, state, computeHash(state));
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
        LargeStateLog thisLog = getLog();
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
     * Given a snapshot received from the state transfer protocol, install it
     * @param state The serialized snapshot
     */
    public abstract void installSnapshot(List<byte[]> state);
    
    /**
     * Returns a serialized snapshot of the application state
     * @return A serialized snapshot of the application state
     */
    public abstract List<byte[]> getSnapshot();
    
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

    public TOMConfiguration getConfig(){
        return config;
    }

    public ServerViewController getSVController(){
        return controller;
    }
    
}
