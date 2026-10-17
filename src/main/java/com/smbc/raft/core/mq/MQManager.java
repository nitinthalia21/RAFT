package com.smbc.raft.core.mq;

import com.ibm.mq.*;
import com.ibm.msg.client.wmq.compat.base.internal.MQC;
import com.smbc.raft.core.config.RunConfig;
import com.smbc.raft.core.session.SessionDataManager;

import java.io.IOException;

public class MQManager {

    private MQQueueManager mqMgr;
    private String queueMgrName;
    private String queueIdentifier;

    public MQManager(String Identifier) {
        queueIdentifier = Identifier;
        if (SessionDataManager.getInstance().getSessionData(queueIdentifier) == null) {
            RunConfig configObj = RunConfig.getInstance();
            MQEnvironment.hostname = configObj.getProperty(queueIdentifier + ".Host");
            MQEnvironment.port = Integer.parseInt(configObj.getProperty(queueIdentifier + ".Port"));
            MQEnvironment.channel = configObj.getProperty(queueIdentifier + ".Channel");
            queueMgrName = configObj.getProperty(queueIdentifier + ".QueueManagerName");
        }
    }

    public void publish(String queueName, String queueMsg) {
        try {
            int openOptions = MQC.MQOO_OUTPUT | MQC.MQOO_INQUIRE | MQC.MQOO_FAIL_IF_QUIESCING;
            if (SessionDataManager.getInstance().getSessionData(queueIdentifier) == null) {
                mqMgr = new MQQueueManager(queueMgrName);
                SessionDataManager.getInstance().setSessionData(queueIdentifier, mqMgr);
            }else{
                mqMgr = (MQQueueManager) SessionDataManager.getInstance().getSessionData(queueIdentifier);
            }
            SessionDataManager.getInstance().setSessionData("Identifier", mqMgr);
            MQQueue myQueue = mqMgr.accessQueue(queueName, openOptions);
            MQPutMessageOptions myPutMsgOptions = new MQPutMessageOptions();
            myPutMsgOptions.options = MQC.MQPMO_NONE;

            // Configuring Queue Manager properties for publishing message
            MQMessage myPutMessage = new MQMessage();
            myPutMessage.clearMessage();
            myPutMessage.persistence = MQC.MQPER_PERSISTENT;

            // change the message format to TEXT
            myPutMessage.format = MQC.MQFMT_STRING;

            myPutMessage.correlationId = MQC.MQCI_NONE;
            myPutMessage.messageId = MQC.MQMI_NONE;
            myPutMessage.writeString(queueMsg);
            myQueue.put(myPutMessage, myPutMsgOptions);
            myQueue.close();
        } catch (MQException e) {
            throw new RuntimeException(e);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

    }
}
