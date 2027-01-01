import {Injectable} from '@angular/core';
import {HttpClient} from "@angular/common/http";
import {Observable} from 'rxjs';


@Injectable({
  providedIn: 'root'
})
export class ActivityClient {

  constructor(private httpClient: HttpClient) {
  }

  copyCalendarToCalendar(startDate, endDate, types, platformDirection, sportTypes?: string[]): Observable<any> {
    const body: any = {startDate, endDate, types, ...platformDirection};
    if (sportTypes && sportTypes.length > 0) {
      body.sportTypes = sportTypes;
    }
    return this.httpClient
      .post(`/api/activity/copy-calendar-to-calendar`, body)
  }

  scheduleCopyCalendarToCalendar(startDate, endDate, types, platformDirection, currentPlatform, sportTypes?: string[]): Observable<any> {
    const body: any = {startDate, endDate, types, ...platformDirection};
    if (sportTypes && sportTypes.length > 0) {
      body.sportTypes = sportTypes;
    }
    return this.httpClient
      .post(`/api/activity/copy-calendar-to-calendar/schedule`,
        body,
        {params: {platform: currentPlatform}}
      )
  }

  getScheduleRequests(platform: string): Observable<any> {
    return this.httpClient.get(`/api/activity/copy-calendar-to-calendar/schedule`, {params: {platform}})
  }

  deleteScheduleRequest(id: any) {
    return this.httpClient.delete(`/api/activity/copy-calendar-to-calendar/schedule/${id}`)
  }

}
