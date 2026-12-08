package com.geely.aicore.mcpserver;

import com.geely.aicore.mcpserver.RPCMessageEventCallback;

// Reconstructed from com.geely.aios.mcp.vehicle (VehicleMcpService.apk).
// Method order matters: AIDL assigns transaction codes 1,2,3 in declaration
// order, and the real Stub has TRANSACTION_sendMessage=1,
// TRANSACTION_registerRPCMessageEvent=2, TRANSACTION_unregisterRPCMessageEvent=3.
// Keep this exact order or calls will hit the wrong method on the real service.
interface IMcpAndroidTransport {
    void sendMessage(String json);
    void registerRPCMessageEvent(RPCMessageEventCallback callback);
    void unregisterRPCMessageEvent(RPCMessageEventCallback callback);
}
