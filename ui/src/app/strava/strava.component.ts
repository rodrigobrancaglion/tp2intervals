import {Component, OnInit} from '@angular/core';
import {
  StravaCopyActivitiesToCalendarComponent
} from "./strava-copy-activities-to-calendar/strava-copy-activities-to-calendar.component";
import {MatExpansionModule} from "@angular/material/expansion";
import {NgIf} from "@angular/common";
import {ConfigurationClient} from "integration/client/configuration.client";
import {Platform} from "integration/platform";
import {MatProgressBarModule} from "@angular/material/progress-bar";

@Component({
  selector: 'app-strava',
  standalone: true,
  imports: [
    StravaCopyActivitiesToCalendarComponent,
    MatExpansionModule,
    NgIf,
    MatProgressBarModule,
  ],
  templateUrl: './strava.component.html',
  styleUrl: './strava.component.scss'
})
export class StravaComponent implements OnInit {
  platformInfo: any = undefined;

  readonly menuPlatform = Platform.STRAVA;

  constructor(
    private configurationClient: ConfigurationClient
  ) {
  }

  ngOnInit(): void {
    this.configurationClient.platformInfo(Platform.STRAVA.key).subscribe(value => {
      this.platformInfo = value;
    });
  }
}
