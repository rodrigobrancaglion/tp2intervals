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
import {WellnessTypes} from "integration/wellness-types";
import {WellnessClient} from "integration/client/wellness.client";
import {NotificationService} from "integration/notification.service";
import {formatDate} from "utils/date-formatter";
import {finalize, switchMap, tap} from "rxjs";

@Component({
  selector: 'mfp-copy-wellness-to-calendar',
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
  templateUrl: './mfp-copy-wellness-to-calendar.component.html',
  styleUrl: './mfp-copy-wellness-to-calendar.component.scss'
})
export class MfpCopyWellnessToCalendarComponent implements OnInit {
  @Input() currentPlatform: any = undefined;

  readonly Platform = Platform;
  readonly todayDate = new Date(new Date().getTime() - 24 * 60 * 60 * 1000);
  readonly tomorrowDate = new Date();

  readonly destinations = [
    { key: Platform.INTERVALS.key, title: Platform.INTERVALS.title },
  ];

  readonly wellnessTypes = WellnessTypes.wellnessTypes;
  readonly selectedWellnessTypes = WellnessTypes.wellnessTypes.map(t => t.value);

  formGroup: FormGroup;
  inProgress = false;
  isScheduling = false;
  scheduleRequests: any[] = [];

  constructor(
    private formBuilder: FormBuilder,
    private wellnessClient: WellnessClient,
    private notificationService: NotificationService
  ) {}

  ngOnInit(): void {
    this.formGroup = this.formBuilder.group({
      destinations: [
        [Platform.INTERVALS.key],
        [this.atLeastOneDestinationValidator]
      ],
      wellnessTypes: [this.selectedWellnessTypes, Validators.required],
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

  submit() {
    const startDate = formatDate(this.formGroup.controls['startDate'].value);
    const endDate = formatDate(this.formGroup.controls['endDate'].value);
    this.copyWellness(startDate, endDate);
  }

  today() {
    const dateFormatted = formatDate(this.todayDate);
    this.copyWellness(dateFormatted, dateFormatted);
  }

  scheduleToday() {
    const platformKey = this.currentPlatform?.key || this.currentPlatform || Platform.MYFITNESSPAL.key;
    const selectedDestinations = this.formGroup.value.destinations;
    const wellnessTypes = this.formGroup.value.wellnessTypes;

    this.isScheduling = true;
    this.wellnessClient.scheduleCopyCalendarToCalendar(
      null,
      null,
      wellnessTypes,
      {
        sourcePlatform: Platform.MYFITNESSPAL.key,
        targetPlatforms: selectedDestinations
      },
      platformKey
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
    this.wellnessClient.deleteScheduleRequest(jobId).pipe(
      switchMap(() => this.loadScheduleRequests()),
      finalize(() => this.isScheduling = false)
    ).subscribe({
      next: () => {
        this.notificationService.success('Deleted job');
      },
      error: () => {}
    });
  }

  mapWellnessTypesToTitles(values: any[]): string {
    return (values || []).map(value => WellnessTypes.getTitle(value)).join(', ');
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

  private copyWellness(startDate: string, endDate: string) {
    const selectedDestinations = this.formGroup.value.destinations;
    const wellnessTypes = this.formGroup.value.wellnessTypes;

    this.inProgress = true;
    this.wellnessClient.copyCalendarToCalendar(startDate, endDate, wellnessTypes, {
      sourcePlatform: Platform.MYFITNESSPAL.key,
      targetPlatforms: selectedDestinations
    }).pipe(
      finalize(() => this.inProgress = false)
    ).subscribe({
      next: (response) => {
        const destTitles = selectedDestinations.map(d => Platform.getTitle(d) || d).join(', ');
        this.notificationService.success(
          `Wellness (Metrics): ${response.copied}<br> Destinations: ${destTitles}<br> From ${response.startDate} to ${response.endDate}`
        );
      },
      error: () => {}
    });
  }

  private loadScheduleRequests() {
    const platformKey = this.currentPlatform?.key || this.currentPlatform || Platform.MYFITNESSPAL.key;

    return this.wellnessClient.getScheduleRequests(platformKey).pipe(
      tap(values => {
        this.scheduleRequests = (values || []).map(value => ({
          id: value.id,
          request: JSON.parse(value.requestJson)
        }));
      })
    );
  }
}
