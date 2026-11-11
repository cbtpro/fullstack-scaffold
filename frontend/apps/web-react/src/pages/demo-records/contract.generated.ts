// Generated from demo-service OpenAPI. See docs/API_CONTRACTS.md.
import type { FsRequest } from '@fs/request';

export interface DemoRecordsQuery {
  page?: number;
  size?: number;
}

export type DemoRecordsResponse = {
  code?: number;
  data?: {
    list?: {
      id?: string;
      name?: string;
    }[];
    pageNum?: number;
    pageSize?: number;
    total?: number;
  };
  message?: string;
  timestamp?: number;
};

export type DemoRecordsPage = NonNullable<DemoRecordsResponse['data']>;

export function getDemoRecords(request: Pick<FsRequest, 'get'>, params: DemoRecordsQuery) {
  return request.get<DemoRecordsPage>('/demo/records', { params });
}
