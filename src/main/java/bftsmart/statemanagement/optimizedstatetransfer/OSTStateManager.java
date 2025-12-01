/**
 * Copyright (c) 2007-2013 Alysson Bessani, Eduardo Alchieri, Paulo Sousa, and the authors indicated in the @author tags
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package bftsmart.statemanagement.optimizedstatetransfer;

import bftsmart.statemanagement.StateManager;
import bftsmart.statemanagement.durability.StateSenderServer;
import bftsmart.statemanagement.optimizedstatetransfer.skiplist.clustered.Cluster;
import bftsmart.statemanagement.standard.StandardSMMessage;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.UnknownHostException;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Queue;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import bftsmart.consensus.messages.ConsensusMessage;
import bftsmart.consensus.messages.MessageFactory;
import bftsmart.reconfiguration.views.View;
import bftsmart.statemanagement.SMMessage;
import bftsmart.tom.core.DeliveryThread;
import bftsmart.tom.core.TOMLayer;
import bftsmart.tom.server.defaultservices.CommandsInfo;
import bftsmart.tom.server.optimizedstatetransfer.OSTApplicationState;
import bftsmart.tom.server.optimizedstatetransfer.OSTSingleRecoverable;
import bftsmart.tom.util.Storage;
import bftsmart.tom.util.TOMUtil;
import bftsmart.consensus.Consensus;
import bftsmart.consensus.Epoch;
import bftsmart.tom.leaderchange.CertifiedDecision;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 *
 * @author Eliã Batista
 *
 */
public class OSTStateManager extends StateManager {

    private Logger logger = LoggerFactory.getLogger(this.getClass());
    private ReentrantLock lockTimer = new ReentrantLock();
    private ReentrantLock clusters = new ReentrantLock();
    private ReentrantLock lock = new ReentrantLock();
    private Timer stateTimer = null;
    private final static long INIT_TIMEOUT = 60000;
    private long timeout = INIT_TIMEOUT;
    private long stateTransferIni;
    private Thread stateThread = null;
    private StateSenderServer stateServer = null;
    private int SMRepliesReceived = 0;
    private Semaphore sema = new Semaphore(0);
    private AtomicBoolean stateInit = new AtomicBoolean(false);
    private AtomicInteger statesRecv = new AtomicInteger(0);
    private boolean allClustersValid = false;
    private int refetch = 0;
    private long SMRequestDeliverTime = 0;
    private long[] clusterValidateTimes = new long[200];

    int currentRegency = -1;
    int currentLeader = -1;
    View currentView = null;
    CertifiedDecision currentProof = null;

    @Override
    public void init(TOMLayer tomLayer, DeliveryThread dt) {
        super.init(tomLayer, dt);
    }

    @Override
    protected void requestState() {
        if (tomLayer.requestsTimer != null) {
            tomLayer.requestsTimer.clearAll();
        }

        SMMessage smsg = new OSTSMMessage(
            SVController.getStaticConf().getProcessId(),
            waitingCID, 
            TOMUtil.SM_REQUEST, 
            null, 
            null,-1,-1,-1,null
        );

        tomLayer.getCommunication().send(SVController.getCurrentViewOtherAcceptors(), smsg);

        logger.info("I just sent a request to the other replicas for the state up to CID " + waitingCID);
        logger.info(LocalTime.now().toString());

        if(refetch == 0) stateTransferIni = System.currentTimeMillis();

        TimerTask stateTask = new TimerTask() {
            public void run() {
                logger.info("Timeout to retrieve state");
                StandardSMMessage msg = new StandardSMMessage(-1, waitingCID, TOMUtil.TRIGGER_SM_LOCALLY, -1, null, null, -1, -1);
                triggerTimeout(msg);
            }
        };

        stateTimer = new Timer("state timer");
        timeout = timeout * 2;
        stateTimer.schedule(stateTask, timeout);
    }

    @Override
    public void stateTimeout() {
        lockTimer.lock();
        logger.debug("Timeout for the state transfer. Requesting again.");
        if (stateTimer != null) {
            stateTimer.cancel();
        }
        SMRepliesReceived=0;
        reset();
        currentRegency = -1;
        currentLeader = -1;
        currentView = null;
        currentProof = null;
        refetch++;
        requestState();
        lockTimer.unlock();
    }

    // private void refetchState() {
    //     if(state == null || !(state instanceof OSTApplicationState)) return;
    //     int total = ((OSTApplicationState)state).getNumClusters();
    //     if(total < 1) return;
    //     List<Integer> missingClusters = new ArrayList<>();
    //     for (int i = 0; i < SVController.getStaticConf().getN(); i++){
    //         if (i == SVController.getStaticConf().getProcessId()) continue;
    //         int senderId = i;
    //         if(senderId > SVController.getStaticConf().getProcessId()) {
    //             senderId--;
    //         }
    //         int numServers = SVController.getStaticConf().getN()-1;
    //         int rangeStart = (total / numServers) * senderId;
    //         int rangeEnd = (senderId == numServers - 1) ? total - 1 : rangeStart + (total / numServers) - 1;
    //         // add all ints from rangeStart to rangeEnd into missingClusters
    //         IntStream.rangeClosed(rangeStart, rangeEnd).forEach(missingClusters::add);
    //     }
    //     // remove already received clusters from missingClusters
    //     clusters.lock();
    //     for(Cluster c : ((OSTApplicationState)state).getClusters()){
    //         missingClusters.remove(Integer.valueOf(c.getIndex()));
    //     }
    //     clusters.unlock();
    //     logger.info("Refetching missing clusters ({} in total)", missingClusters.size());
    //     refetchClusters(missingClusters, ((OSTApplicationState)state));
    // }

    @Override
    public void SMRequestDeliver(SMMessage msg, boolean isBFT) {
        if (SVController.getStaticConf().isStateTransferEnabled() && dt.getRecoverer() != null) {

            SMRequestDeliverTime = System.currentTimeMillis();
            
            logger.info("Received SM request from " + msg.getSender() + " for cid " + msg.getCID());

            // if (SVController.getStaticConf().getByantineReplica() == SVController.getStaticConf().getProcessId()){
            //     logger.info("Byzantine replica omitting response ...");
            //     return;
            // }

            int sender = msg.getSender();
            
            InetSocketAddress address = SVController.getCurrentView().getAddress(SVController.getStaticConf().getProcessId());
            String myIp = address.getHostName();
            int myId = SVController.getStaticConf().getProcessId();
            int port = 4444 + myId;

            address = new InetSocketAddress(myIp, port);

            SMMessage smsg = new OSTSMMessage(
                myId,
                msg.getCID(), 
                TOMUtil.SM_REPLY, 
                null, 
                SVController.getCurrentView(),
                tomLayer.getSynchronizer().getLCManager().getLastReg(), 
                tomLayer.execManager.getCurrentLeader(),
                -1,
                address
            );

            int[] targets = {sender};

            tomLayer.getCommunication().send(targets, smsg);

            if (stateThread == null) {
                stateServer = new StateSenderServer(port);
                stateServer.setRecoverable(dt.getRecoverer());
                // stateServer.setRequest((OSTSMMessage)msg);
                stateThread = new Thread(stateServer);
                stateThread.start();
            }
            stateServer.setRequest((OSTSMMessage)msg);
            stateServer.setSMRequestDeliverTime(SMRequestDeliverTime);
        }
    }

    @Override
    public void SMReplyDeliver(SMMessage smmsg, boolean isBFT) {

        lockTimer.lock();

        OSTSMMessage ostReply = (OSTSMMessage) smmsg;

        if (SVController.getStaticConf().isStateTransferEnabled()) {
            if (waitingCID != -1 && ostReply.getCID() == waitingCID) {

                logger.info("Received SM reply from " + smmsg.getSender());
                logger.info(LocalTime.now().toString());
                SMRepliesReceived++;

                new Thread(
                    new Runnable(){
                        @Override
                        public void run() {
                            downloadAndValidateClusters(ostReply);
                        }
                    }
                ).start();

                if(SMRepliesReceived >= (SVController.getCurrentViewN()-1)){
                    logger.info("Received all SM replies, will wait for all clusters to be downloaded");
                    
                    try {
                        sema.acquire();
                    } catch (InterruptedException e) {
                        e.printStackTrace();
                    }

                    if (!appStateOnly) {
                        if (enoughRegencies(ostReply.getRegency()) && currentRegency == -1 && ostReply.getRegency() != -1 ) {
                            currentRegency = ostReply.getRegency();
                        }
                        if (enoughLeaders(ostReply.getLeader()) && currentLeader == -1 && ostReply.getLeader() != -1 ) {
                            currentLeader = ostReply.getLeader();
                        }
                        if (enoughViews(ostReply.getView()) && currentView == null && ostReply.getView() != null) {
                            currentView = ostReply.getView();
                        }
                        if (enoughProofs(waitingCID, this.tomLayer.getSynchronizer().getLCManager()) && currentProof == null) {
                            currentProof = state.getCertifiedDecision(SVController);
                        }
                    }
                    else {
                        currentLeader = tomLayer.execManager.getCurrentLeader();
                        currentRegency = tomLayer.getSynchronizer().getLCManager().getLastReg();
                        currentView = SVController.getCurrentView();
                    }

                    // if(!allClustersValid) {
                    //     lockTimer.unlock();
                    //     return;
                    // }
            
                    if (
                        // otherReplicaState != null && 
                        // haveState == 1 && 
                        allClustersValid &&
                        currentRegency > -1 && 
                        currentLeader > -1 && 
                        currentView != null && 
                        (!isBFT || currentProof != null || appStateOnly)
                    ){

                        logger.info("Received state from all replicas. Installing it...");

                        tomLayer.getSynchronizer().getLCManager().setLastReg(currentRegency);
                        tomLayer.getSynchronizer().getLCManager().setNextReg(currentRegency);
                        tomLayer.getSynchronizer().getLCManager().setNewLeader(currentLeader);
                        tomLayer.execManager.setNewLeader(currentLeader);

                        if (currentProof != null && !appStateOnly) {

                            logger.debug("Installing proof for consensus " + waitingCID);

                            Consensus cons = execManager.getConsensus(waitingCID);
                            Epoch e = null;

                            for (ConsensusMessage cm : currentProof.getConsMessages()) {

                                e = cons.getEpoch(cm.getEpoch(), true, SVController);
                                if (e.getTimestamp() != cm.getEpoch()) {

                                    logger.warn("Strange... proof contains messages from more than just one epoch");
                                    e = cons.getEpoch(cm.getEpoch(), true, SVController);
                                }
                                e.addToProof(cm);

                                if (cm.getType() == MessageFactory.ACCEPT) {
                                    e.setAccept(cm.getSender(), cm.getValue());
                                } else if (cm.getType() == MessageFactory.WRITE) {
                                    e.setWrite(cm.getSender(), cm.getValue());
                                }

                            }

                            if (e != null) {

                                byte[] hash = tomLayer.computeHash(currentProof.getDecision());
                                e.propValueHash = hash;
                                e.propValue = currentProof.getDecision();
                                e.deserializedPropValue = tomLayer.checkProposedValue(currentProof.getDecision(), false);
                                cons.decided(e, false);

                                logger.info("Successfully installed proof for consensus " + waitingCID);

                            } else {
                                logger.error("Failed to install proof for consensus " + waitingCID);

                            }

                        }

                        // I might have timed out before invoking the state transfer, so
                        // stop my re-transmission of STOP messages for all regencies up to the current one
                        if (currentRegency > 0) {
                            tomLayer.getSynchronizer().removeSTOPretransmissions(currentRegency - 1);
                        }
                        //if (currentRegency > 0)
                        //    tomLayer.requestsTimer.setTimeout(tomLayer.requestsTimer.getTimeout() * (currentRegency * 2));

                        dt.pauseDecisionDelivery();
                        waitingCID = -1;

                        long update = System.currentTimeMillis();

                        dt.update(state);

                        logger.info("Update state took: " + (System.currentTimeMillis()-update));

                        logger.info("State transfer took " + (System.currentTimeMillis()-stateTransferIni) + "ms");

                        if (!appStateOnly && execManager.stopped()) {
                            Queue<ConsensusMessage> stoppedMsgs = execManager.getStoppedMsgs();
                            for (ConsensusMessage stopped : stoppedMsgs) {
                                if (stopped.getNumber() > state.getLastCID() /*msg.getCID()*/) {
                                    execManager.addOutOfContextMessage(stopped);
                                }
                            }
                            execManager.clearStopped();
                            execManager.restart();
                        }

                        tomLayer.processOutOfContext();

                        if (SVController.getCurrentViewId() != currentView.getId()) {
                            logger.info("Installing current view!");
                            SVController.reconfigureTo(currentView);
                        }

                        isInitializing = false;

                        dt.canDeliver();
                        dt.resumeDecisionDelivery();

                        reset();

                        currentRegency = -1;
                        currentLeader = -1;
                        currentView = null;
                        currentProof = null;
    

                        logger.info("I updated the state!");

                        tomLayer.requestsTimer.Enabled(true);
                        tomLayer.requestsTimer.startTimer();
                        if (stateTimer != null) {
                            stateTimer.cancel();
                        }

                        if (appStateOnly) {
                            appStateOnly = false;
                            tomLayer.getSynchronizer().resumeLC();
                        }
                    }
                }
            }
        }

        lockTimer.unlock();
    }

    private void downloadAndValidateClusters(OSTSMMessage ostReply){

        InetSocketAddress address = ostReply.getAddress();
        Socket clientSocket;
        OSTApplicationState stateReceived = null;
        try {
            clientSocket = new Socket(address.getHostName(), address.getPort());
            ObjectInputStream in = new ObjectInputStream(clientSocket.getInputStream());
            stateReceived = (OSTApplicationState) in.readObject();
            clientSocket.close();
        } catch (UnknownHostException e) {
            logger.error("Failed to connect to address", e);
        } catch (IOException e) {
            logger.error("Failed to connect to address", e);
        } catch (ClassNotFoundException e) {
            logger.error("Failed to deserialize application state object", e);
        }

        logger.info("Time to receive state from replica "  + ostReply.getSender() + ": " + (System.currentTimeMillis()-stateTransferIni));

        if(stateInit.compareAndSet(false, true)) {
            state = new OSTApplicationState(
                stateReceived.getMessageBatches(), 
                stateReceived.getLastCheckpointCID(), 
                stateReceived.getLastCID(), 
                ostReply.getSender(), 
                stateReceived.getLastReplies(), 
                stateReceived.getLastRepliesHash(), 
                new ArrayList<>(), 
                stateReceived.getVersion(), 
                stateReceived.getSkipListSize(),
                stateReceived.getNumClusters()
            );
        }

        long ini = System.currentTimeMillis();
        List<Integer> invalidClusters = processAndValidateClusters(stateReceived);
        clusterValidateTimes[ostReply.getSender()] = System.currentTimeMillis()-ini;

        lock.lock();
        senderRegencies.put(ostReply.getSender(), ostReply.getRegency());
        senderLeaders.put(ostReply.getSender(), ostReply.getLeader());
        senderViews.put(ostReply.getSender(), ostReply.getView());
        senderProofs.put(ostReply.getSender(), stateReceived.getCertifiedDecision(SVController));
        lock.unlock();

        if(!invalidClusters.isEmpty()) {
            logger.info("Received invalid clusters from " + ostReply.getSender() + ": " + invalidClusters);
            refetchClusters(invalidClusters, stateReceived);
            sema.release();
            return;
        }

        logger.info("Received {} clusters from {}", stateReceived.getClusters().size(), ostReply.getSender());

        logger.info("Log size is {}", calcLogSize(stateReceived));

        int statesRecvValue = statesRecv.incrementAndGet();

        if(
            statesRecvValue == (SVController.getCurrentViewN()-1) &&
            ((OSTSingleRecoverable) dt.getRecoverer()).rebuildAndValidateSkipList(((OSTApplicationState)state))
        ){
            logger.info("Time to validate all clusters: {}", Arrays.stream(clusterValidateTimes).sum());
            logger.info("All clusters are valid and skiplist is rebuilt");
            allClustersValid = true;
            sema.release();

        }



        // lockTimer.lock();

        

        // // logger.info(stateReceived.getVersion() + " - " + stateReceived.getSkipListSize());
        // // System.exit(0);

        // if (receivedAllClusters()) {
    
            
        //     // else if (otherReplicaState == null && (SVController.getCurrentViewN() / 2) < getReplies()) {
        //     //     waitingCID = -1;
        //     //     reset();

        //     //     if (stateTimer != null) {
        //     //         stateTimer.cancel();
        //     //     }

        //     //     if (appStateOnly) {
        //     //         requestState();
        //     //     }
        //     // } 
        //     // else if (haveState == -1) {
        //     //     logger.debug("The replica from which I expected the state, sent one which doesn't match the hash of the others, or it never sent it at all");

        //     //     // changeReplica();
        //     //     reset();
        //     //     requestState();

        //     //     if (stateTimer != null) {
        //     //         stateTimer.cancel();
        //     //     }
        //     // } 
        //     // else if (haveState == 0 && (SVController.getCurrentViewN() - SVController.getCurrentViewF()) <= getReplies()) {

        //     //     logger.debug("Could not obtain the state, retrying");
        //     //     reset();
        //     //     if (stateTimer != null) {
        //     //         stateTimer.cancel();
        //     //     }
        //     //     waitingCID = -1;
        //     //     //requestState();
        //     // } 
        //     else {
        //         logger.debug("State transfer not yet finished");

        //     }
        // }
        // else {
        //     logger.info("State transfer not yet finished. Didnt receveive all clusters");
        // }
        
        // lockTimer.unlock();
    }

    private String calcLogSize(OSTApplicationState stateReceived) {
        try {
            long sum = 0;
            // int valsize = ((OSTSingleRecoverable) dt.getRecoverer()).getValueSize();
            for(CommandsInfo ci : stateReceived.getMessageBatches()){

                for(int i = 0; i < ci.commands.length; i++) {
                    // appExecuteOrdered(cmds[i], msgCtxs[i]);
                    sum += ci.commands[i].length;
                }

                // sum += (ci.commands.length * valsize);
            }
            return Storage.convertBytes(sum);
        }
        catch(Exception e){
            return "Unknonw";
        }
    }

    private void refetchClusters(List<Integer> invalidClusters, OSTApplicationState state) {
        // TODO: blacklist the sender

        SMMessage smsg = new OSTSMMessage(
            SVController.getStaticConf().getProcessId(),
            waitingCID, 
            TOMUtil.SM_REQUEST, 
            null, 
            null, 
            -1, -1, 
            null, 
            state.getVersion(), -1, null, 
            invalidClusters
        );

        tomLayer.getCommunication().send(new int[]{0}, smsg);
        logger.info("I just sent a request to 0 for refetching invalid clusters "+ invalidClusters);
    }

    private List<Integer> processAndValidateClusters(OSTApplicationState receivedState) {
        List<Integer> invalidClusters = new ArrayList<>();
        for (Cluster cluster : receivedState.getClusters()) {
            cluster.setClusterLevel(((OSTSingleRecoverable) dt.getRecoverer()).getClusterLevel());

            // assemble the proof
            cluster.assembleProof();
            // assemble the nodes
            cluster.assembleNodes(receivedState.getVersion());

            if(!cluster.validate(receivedState.getVersion())){
                logger.info("Cluster " + cluster.getIndex() + " is invalid, version " + receivedState.getVersion());
                invalidClusters.add(cluster.getIndex());
            }
            else {
                clusters.lock();
                ((OSTApplicationState)state).getClusters().add(cluster);
                clusters.unlock();
            }
        }
        return invalidClusters;
    }

    /**
     * Search in the received states table for a state that was not sent by the
     * expected replica. This is used to compare both states after received the
     * state from expected and other replicas.
     *
     * @return The state sent from other replica
     */

    // private ApplicationState getOtherReplicaState() {
    //     int[] processes = SVController.getCurrentViewProcesses();
    //     for (int process : processes) {
    //         if (process == replica) {
    //             continue;
    //         } else {
    //             ApplicationState otherState = senderStates.get(process);
    //             if (otherState != null) {
    //                 return otherState;
    //             }
    //         }
    //     }
    //     return null;
    // }

    // protected boolean receivedAllClusters() {
    //     if(senderStates.size() >= SVController.getCurrentViewN()-1) {
    //         logger.info("Received all clusters, state clusters size: " + ((OSTApplicationState)state).getClusters().size());
    //         return ((OSTSingleRecoverable) dt.getRecoverer()).rebuildAndValidateSkipList(((OSTApplicationState)state));
    //     }
    //     return false;
    // }

    // private int getNumEqualStates() {
    //     List<ApplicationState> states = new ArrayList<ApplicationState>(receivedStates());
    //     int match = 0;
    //     for (ApplicationState st1 : states) {
    //         int count = 0;
    //         for (ApplicationState st2 : states) {
    //             if (st1 != null && st1.equals(st2)) {
    //                 count++;
    //             }
    //         }
    //         if (count > match) {
    //             match = count;
    //         }
    //     }
    //     return match;
    // }

}
