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
package bftsmart.statemanagement.durability;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.LocalTime;

import bftsmart.statemanagement.ApplicationState;
import bftsmart.statemanagement.SMMessage;
import bftsmart.statemanagement.optimizedstatetransfer.OSTSMMessage;
import bftsmart.statemanagement.standard.StandardStateManagerSocket;
import bftsmart.tom.server.Recoverable;
import bftsmart.tom.server.defaultservices.DefaultSingleRecoverableSocket;
import bftsmart.tom.server.durability.DurabilityCoordinator;
import bftsmart.tom.server.optimizedstatetransfer.OSTSingleRecoverable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class StateSenderServer implements Runnable {
    
     private Logger logger = LoggerFactory.getLogger(this.getClass());

	private ServerSocket server;
	private ApplicationState state;
	// private Recoverable recoverable;
	private DurabilityCoordinator coordinator;
	private OSTSingleRecoverable ostRecover;
	private DefaultSingleRecoverableSocket defRecover;
	private CSTRequest request;
	private OSTSMMessage ostReq;
	private SMMessage smrequest;
	private long SMRequestDeliverTime;
	
	// public void setState(ApplicationState state) {
	// 	this.state = state;
	// }
	
	public void setRecoverable(Recoverable recoverable) {
		if(recoverable instanceof OSTSingleRecoverable){
			ostRecover = (OSTSingleRecoverable)recoverable;
		} 
		else if(recoverable instanceof DefaultSingleRecoverableSocket){
			defRecover = (DefaultSingleRecoverableSocket)recoverable;
		}
		else {
			// this.recoverable = recoverable;
			coordinator = (DurabilityCoordinator)(recoverable);
		}
	}
	
	public void setRequest(CSTRequest request) {
		this.request = request;
	}

	public void setRequest(OSTSMMessage request) {
		this.ostReq = request;
	}

	public void setRequest(SMMessage request) {
		this.smrequest = request;
	}

	public StateSenderServer(int port) {
		try {
			server = new ServerSocket(port);
		} catch (IOException e) {
			logger.error("Could not open server socket",e);
		}
	}

	public void setSMRequestDeliverTime(long SMRequestDeliverTime){
		this.SMRequestDeliverTime = SMRequestDeliverTime;
	}

	@Override
	public void run() {
		while(true){
			try {
				Socket socket = server.accept();

				logger.info("Connected on socket " + socket + "; time to accept connection: " + (System.currentTimeMillis() - SMRequestDeliverTime));
				logger.info(LocalTime.now().toString());

				StateSender sender = new StateSender(socket);
				long timeToGetState = System.currentTimeMillis();
				if(ostRecover != null)
					state = ostRecover.getState(ostReq);
				else if (defRecover != null)
					state = defRecover.getState(smrequest.getCID(), true);
				else
					state = coordinator.getState(request);
				logger.info("Time to get the state: {}", (System.currentTimeMillis() - timeToGetState));
				sender.setState(state);
				sender.setSMRequestDeliverTime(SMRequestDeliverTime);
				new Thread(sender).start();
			} catch (IOException e) {
				logger.error("Problem executing StateSenderServer thread",e);
			}
		}
	}

}
