import {Component, Input, OnInit} from '@angular/core';
import {
  AbstractControl,
  FormBuilder,
  FormGroup,
  FormsModule,
  ReactiveFormsModule,
  ValidationErrors,
  Validators
} from "@angular/forms";
import {MatButtonModule} from "@angular/material/button";
import {MatFormFieldModule} from "@angular/material/form-field";
import {MatInputModule} from "@angular/material/input";
import {MatProgressBarModule} from "@angular/material/progress-bar";
import {MatDatepickerModule} from "@angular/material/datepicker";
import {MatSnackBarModule} from "@angular/material/snack-bar";
import {MatSelectModule} from "@angular/material/select";
import {MatCheckboxModule} from "@angular/material/checkbox";
import {MatDividerModule} from "@angular/material/divider";
import {MatListModule} from "@angular/material/list";
import {MatTooltipModule} from "@angular/material/tooltip";
import {NgIf} from "@angular/common";
import {Platform} from "integration/platform";
import {ActivitiesTypes} from "integration/activities-types";
import {StravaSportOption, StravaSportTypes} from "integration/strava-sport-types";
import {ActivityClient} from "integration/client/activity.client";
import {NotificationService} from "integration/notification.service";
import {formatDate} from "utils/date-formatter";
import {finalize, switchMap, tap} from "rxjs";

@Component({
  selector: 'strava-copy-activities-to-calendar',
  standalone: true,
  imports: [
    FormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    ReactiveFormsModule,
    MatProgressBarModule,
    MatDatepickerModule,
    MatSnackBarModule,
    MatSelectModule,
    MatCheckboxModule,
    MatDividerModule,
    MatListModule,
    MatTooltipModule,
    NgIf,
  ],
  templateUrl: './strava-copy-activities-to-calendar.component.html',
  styleUrl: './strava-copy-activities-to-calendar.component.scss'
})
export class StravaCopyActivitiesToCalendarComponent implements OnInit {
  @Input() currentPlatform: any = undefined;

  readonly Platform = Platform;
  readonly todayDate = new Date();
  readonly tomorrowDate = new Date(new Date().getTime() + 24 * 60 * 60 * 1000);

  readonly destinations = [
    { key: Platform.TRAINING_PEAKS.key, title: Platform.TRAINING_PEAKS.title },
    { key: Platform.INTERVALS.key, title: Platform.INTERVALS.title },
  ];

  readonly activitiesTypes = [
    {title: "Activity", value: "ACTIVITY"},
    {title: "RPE", value: "RPE"},
  ];
  readonly selectedActivitiesTypes = ['ACTIVITY', 'RPE'];

  readonly sportTypes: StravaSportOption[] = StravaSportTypes.sportTypes;
  readonly selectedSportTypes = ['WeightTraining'];
  sportFilterText = '';

  formGroup: FormGroup;
  inProgress = false;
  isScheduling = false;
  scheduleRequests: any[] = [];

  constructor(
    private formBuilder: FormBuilder,
    private activityClient: ActivityClient,
    private notificationService: NotificationService
  ) {}

  ngOnInit(): void {
    this.formGroup = this.formBuilder.group({
      destinations: [
        [Platform.TRAINING_PEAKS.key, Platform.INTERVALS.key],
        [this.atLeastOneDestinationValidator]
      ],
      activitiesTypes: [this.selectedActivitiesTypes, Validators.required],
      sportTypes: [this.selectedSportTypes, Validators.required],
      startDate: [this.todayDate, Validators.required],
      endDate: [this.tomorrowDate, Validators.required],
    });

    this.loadScheduleRequests().subscribe();
  }

  private atLeastOneDestinationValidator(control: AbstractControl): ValidationErrors | null {
    const value = control.value;
    if (!value || !Array.isArray(value) || value.length === 0) {
      return { required: true };
    }
    return null;
  }

  isDestinationSelected(key: string): boolean {
    const list = this.formGroup?.controls['destinations']?.value || [];
    return list.includes(key);
  }

  toggleDestination(key: string, checked: boolean) {
    const current = [...(this.formGroup.controls['destinations'].value || [])];
    if (checked) {
      if (!current.includes(key)) {
        current.push(key);
      }
    } else {
      const idx = current.indexOf(key);
      if (idx !== -1) {
        current.splice(idx, 1);
      }
    }
    this.formGroup.controls['destinations'].setValue(current);
    this.formGroup.controls['destinations'].markAsTouched();
    this.formGroup.controls['destinations'].updateValueAndValidity();
  }

  filteredSportTypes(): StravaSportOption[] {
    const query = this.sportFilterText.trim().toLowerCase();
    if (!query) {
      return this.sportTypes;
    }
    return this.sportTypes.filter(s =>
      s.title.toLowerCase().includes(query) || s.value.toLowerCase().includes(query)
    );
  }

  selectAllSports() {
    this.formGroup.controls['sportTypes'].setValue(this.sportTypes.map(s => s.value));
    this.formGroup.controls['sportTypes'].markAsTouched();
  }

  clearAllSports() {
    this.formGroup.controls['sportTypes'].setValue([]);
    this.formGroup.controls['sportTypes'].markAsTouched();
  }

  selectedSportsSummary(): string {
    const selected: string[] = this.formGroup?.controls['sportTypes']?.value || [];
    if (selected.length === 0) {
      return '';
    }
    if (selected.length === this.sportTypes.length) {
      return `All sports (${selected.length})`;
    }
    if (selected.length <= 2) {
      return selected.map(v => StravaSportTypes.getTitle(v)).join(', ');
    }
    return `${StravaSportTypes.getTitle(selected[0])} (+${selected.length - 1} more)`;
  }

  submit() {
    const startDate = formatDate(this.formGroup.controls['startDate'].value);
    const endDate = formatDate(this.formGroup.controls['endDate'].value);
    this.copyActivities(startDate, endDate);
  }

  today() {
    const todayFormatted = formatDate(this.todayDate);
    this.copyActivities(todayFormatted, todayFormatted);
  }

  scheduleToday() {
    const platformKey = this.currentPlatform?.key || this.currentPlatform || Platform.STRAVA.key;
    const selectedDestinations = this.formGroup.value.destinations;
    const activitiesTypes = this.formGroup.value.activitiesTypes;
    const sportTypes = this.formGroup.value.sportTypes;

    this.isScheduling = true;
    this.activityClient.scheduleCopyCalendarToCalendar(
      null,
      null,
      activitiesTypes,
      {
        sourcePlatform: Platform.STRAVA.key,
        targetPlatforms: selectedDestinations
      },
      platformKey,
      sportTypes
    ).pipe(
      switchMap(() => this.loadScheduleRequests()),
      finalize(() => this.isScheduling = false)
    ).subscribe({
      next: () => {
        this.notificationService.success('Scheduled sync job');
      },
      error: () => {}
    });
  }

  deleteJob(jobId: any) {
    this.isScheduling = true;
    this.activityClient.deleteScheduleRequest(jobId).pipe(
      switchMap(() => this.loadScheduleRequests()),
      finalize(() => this.isScheduling = false)
    ).subscribe({
      next: () => {
        this.notificationService.success('Deleted job');
      },
      error: () => {}
    });
  }

  mapActivitiesTypesToTitles(values: any[]): string {
    return (values || []).map(value => ActivitiesTypes.getTitle(value)).join(', ');
  }

  mapSportTypesToTitles(values: string[]): string {
    if (!values || values.length === 0) {
      return 'All';
    }
    if (values.length === this.sportTypes.length) {
      return `All (${values.length})`;
    }
    return values.map(v => StravaSportTypes.getTitle(v)).join(', ');
  }

  getTargetsTitle(req: any): string {
    if (req.targetPlatforms && req.targetPlatforms.length > 0) {
      return req.targetPlatforms.map(p => Platform.getTitle(p) || p).join(', ');
    }
    if (req.targetPlatform) {
      return Platform.getTitle(req.targetPlatform) || req.targetPlatform;
    }
    return '';
  }

  private copyActivities(startDate: string, endDate: string) {
    const selectedDestinations = this.formGroup.value.destinations;
    const activitiesTypes = this.formGroup.value.activitiesTypes;
    const sportTypes = this.formGroup.value.sportTypes;

    this.inProgress = true;
    this.activityClient.copyCalendarToCalendar(
      startDate,
      endDate,
      activitiesTypes,
      {
        sourcePlatform: Platform.STRAVA.key,
        targetPlatforms: selectedDestinations
      },
      sportTypes
    ).pipe(
      finalize(() => this.inProgress = false)
    ).subscribe({
      next: (response) => {
        const savedByPlatform = response.savedByPlatform || {};
        const destTitles = selectedDestinations.map(d => {
          const title = Platform.getTitle(d) || d;
          return selectedDestinations.length > 1 && savedByPlatform[d] !== undefined
            ? `${title} (${savedByPlatform[d]})`
            : title;
        }).join(', ');
        this.notificationService.success(
          `Found: ${response.filteredOut}<br> Saved: ${response.copied}<br> Destinations: ${destTitles}<br> From ${response.startDate} to ${response.endDate}`
        );
      },
      error: () => {}
    });
  }

  private loadScheduleRequests() {
    const platformKey = this.currentPlatform?.key || this.currentPlatform || Platform.STRAVA.key;
    return this.activityClient.getScheduleRequests(platformKey).pipe(
      tap(values => {
        this.scheduleRequests = (values || []).map(value => ({
          id: value.id,
          request: JSON.parse(value.requestJson)
        }));
      })
    );
  }
}
