import { api } from "../../../shared/api";

export type SecuritySessionResponse = {
  id: string;
  examId: string;
  status: string;
  screenShareVerified?: boolean;
};

export async function startSecuritySession(examId: string): Promise<SecuritySessionResponse> {
  const { data } = await api.post<SecuritySessionResponse>(`/v1/candidate/exams/${examId}/security/start`);
  return data;
}

export async function verifySecuritySession(examId: string): Promise<SecuritySessionResponse> {
  const { data } = await api.post<SecuritySessionResponse>(`/v1/candidate/exams/${examId}/security/verify`);
  return data;
}

/**
 * Requests browser screen sharing, notifies backend, and fires `onShareEnded`
 * immediately when the student stops sharing or the media track ends.
 */
export async function startMonitoredScreenShare(
  examId: string,
  onShareEnded: () => void,
): Promise<MediaStream> {
  const stream = await navigator.mediaDevices.getDisplayMedia({
    video: true,
    audio: false,
  });
  const videoTrack = stream.getVideoTracks()[0];
  const settings = videoTrack?.getSettings?.() ?? {};
  const displaySurface = (settings as { displaySurface?: string }).displaySurface ?? "UNKNOWN";

  await api.post(`/v1/candidate/exams/${examId}/screen-share/start`, {
    displaySurface,
  });

  if (videoTrack) {
    videoTrack.onended = () => {
      onShareEnded();
    };
  }
  return stream;
}
