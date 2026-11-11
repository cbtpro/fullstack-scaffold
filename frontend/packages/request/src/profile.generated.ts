// Generated from user-service OpenAPI. See docs/API_CONTRACTS.md.
import type { FsRequest } from './index';

export interface ProfileDetails {
  createTime?: string | null;
  email?: string | null;
  id: number | string;
  nickname?: string | null;
  phone?: string | null;
  status?: number | null;
  updateTime?: string | null;
  username: string;
}

export interface ProfileUpdateRequest {
  email?: string | null;
  nickname?: string | null;
  phone?: string | null;
}

export function getProfile(request: Pick<FsRequest, 'get'>) {
  return request.get<ProfileDetails>('/user/profile');
}

export function updateProfile(request: Pick<FsRequest, 'put'>, data: ProfileUpdateRequest) {
  return request.put<ProfileDetails>('/user/profile', data);
}
