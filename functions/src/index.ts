import {initializeApp} from "firebase-admin/app";
import {setGlobalOptions} from "firebase-functions";

initializeApp();
setGlobalOptions({region: "asia-southeast1", maxInstances: 10});

export {
  acceptAll,
  approveJoin,
  createRoom,
  endRoom,
  findNearbyRooms,
  leaveRoom,
  rejoinRoom,
  requestJoin,
  updateRoomSettings,
} from "./rooms";