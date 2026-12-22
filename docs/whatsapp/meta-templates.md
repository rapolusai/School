# WhatsApp message templates for Meta approval

Generated from `MessageTemplates` by `MetaTemplatesTest`; do not edit by hand.

Submit each one in WhatsApp Manager > Message templates > Create template:

- Category: **Utility** (school updates a parent expects; not marketing).
- Name: exactly as below. Language: **English** (code `en`).
- Variable type: **Name** (named variables), then paste the body as written.
- Give each variable the sample shown, so Meta can review the text.

A message whose template Meta has not approved fails with "Meta has not approved this message template yet" in the school's message log; nothing else is affected.

## admissions_enquiry_ack

```
Thank you for your enquiry at {{school}} for {{child}} ({{class}}). Our admissions team will contact you soon.
```

Samples: `child` = Arjun Sharma, `class` = Class 5 A, `school` = Rapolus Demo School

## attendance_absence

```
Dear {{guardian}}, {{student}} ({{class}}) was marked absent at {{school}} on {{date}}. Please contact the school if this is unexpected.
```

Samples: `class` = Class 5 A, `date` = 23 Dec 2026, `guardian` = Anitha Sharma, `school` = Rapolus Demo School, `student` = Arjun Sharma

## billing_cancel_scheduled

```
{{school}}: your Rapolus subscription has been cancelled ({{by}}). The school keeps working until {{date}}; after that it is suspended and nobody can sign in. You can keep the subscription from Billing in Rapolus until then.
```

Samples: `by` = sample by, `date` = 23 Dec 2026, `school` = Rapolus Demo School

Note: Meta may refuse a body that starts or ends with a variable; add a word there in the template if it is rejected.

## billing_cancel_withdrawn

```
{{school}}: the cancellation of your Rapolus subscription has been withdrawn ({{by}}). The subscription continues as before.
```

Samples: `by` = sample by, `school` = Rapolus Demo School

Note: Meta may refuse a body that starts or ends with a variable; add a word there in the template if it is rejected.

## billing_invoice_issued

```
{{school}}: Rapolus invoice {{invoiceNo}} for {{amount}} has been issued and is due on {{date}}. Open Billing in Rapolus to see it and pay online or by bank transfer.
```

Samples: `amount` = Rs 4,500, `date` = 23 Dec 2026, `invoiceNo` = sample invoiceNo, `school` = Rapolus Demo School

Note: Meta may refuse a body that starts or ends with a variable; add a word there in the template if it is rejected.

## billing_invoice_paid

```
{{school}}: thank you. Rapolus received {{amount}} for invoice {{invoiceNo}} on {{date}}. The invoice is now fully paid.
```

Samples: `amount` = Rs 4,500, `date` = 23 Dec 2026, `invoiceNo` = sample invoiceNo, `school` = Rapolus Demo School

Note: Meta may refuse a body that starts or ends with a variable; add a word there in the template if it is rejected.

## billing_past_due

```
{{school}}: your Rapolus subscription is past due. Please pay the open invoices from Billing in Rapolus soon: a school that stays unpaid is suspended, and then nobody can sign in.
```

Samples: `school` = Rapolus Demo School

Note: Meta may refuse a body that starts or ends with a variable; add a word there in the template if it is rejected.

## billing_reactivated

```
{{school}} is active on Rapolus again. Everyone can sign in as before.
```

Samples: `school` = Rapolus Demo School

Note: Meta may refuse a body that starts or ends with a variable; add a word there in the template if it is rejected.

## billing_read_only

```
{{school}} is now read-only on Rapolus: everyone can still sign in and see all records, but nothing can be changed until the subscription is paid. {{reason}} Pay from Billing in the app to continue.
```

Samples: `reason` = sample reason, `school` = Rapolus Demo School

Note: Meta may refuse a body that starts or ends with a variable; add a word there in the template if it is rejected.

## billing_renewal_reminder

```
{{school}}: your Rapolus subscription renews on {{date}}, and its next invoice will be about {{amount}}. To change the plan or cancel, use Billing in Rapolus before then.
```

Samples: `amount` = Rs 4,500, `date` = 23 Dec 2026, `school` = Rapolus Demo School

Note: Meta may refuse a body that starts or ends with a variable; add a word there in the template if it is rejected.

## billing_suspended

```
{{school}} has been suspended on Rapolus, so nobody can sign in. Reason: {{reason}} Contact Rapolus to have it reactivated.
```

Samples: `reason` = sample reason, `school` = Rapolus Demo School

Note: Meta may refuse a body that starts or ends with a variable; add a word there in the template if it is rejected.

## billing_trial_ending

```
{{school}}: your Rapolus free trial ends on {{date}}. To keep using Rapolus, add your billing details on the Billing page and contact Rapolus to start a plan.
```

Samples: `date` = 23 Dec 2026, `school` = Rapolus Demo School

Note: Meta may refuse a body that starts or ends with a variable; add a word there in the template if it is rejected.

## calendar_reminder

```
Reminder from {{school}}: {{title}} on {{date}}.
```

Samples: `date` = 23 Dec 2026, `school` = Rapolus Demo School, `title` = sample title

## chat_to_parent

```
Dear {{guardian}}, {{teacher}} sent you a message about {{student}} in the {{school}} app. Open the app to read and reply.
```

Samples: `guardian` = Anitha Sharma, `school` = Rapolus Demo School, `student` = Arjun Sharma, `teacher` = sample teacher

## chat_to_staff

```
Dear {{teacher}}, {{parent}}, a parent of {{student}}, sent you a message in the {{school}} app. Open the app to read and reply.
```

Samples: `parent` = Anitha Sharma, `school` = Rapolus Demo School, `student` = Arjun Sharma, `teacher` = sample teacher

## communication_circular

```
Circular from {{school}}: {{title}}. {{summary}}
```

Samples: `school` = Rapolus Demo School, `summary` = sample summary, `title` = sample title

Note: Meta may refuse a body that starts or ends with a variable; add a word there in the template if it is rejected.

## exams_results_published

```
Dear {{guardian}}, the {{exam}} results of {{student}} ({{class}}) at {{school}} are now available. Open the school app to see the report card.
```

Samples: `class` = Class 5 A, `exam` = sample exam, `guardian` = Anitha Sharma, `school` = Rapolus Demo School, `student` = Arjun Sharma

## fees_receipt

```
Dear {{guardian}}, {{school}} received {{amount}} towards the fees of {{student}} on {{date}}. Receipt no. {{receiptNo}}. Thank you.
```

Samples: `amount` = Rs 4,500, `date` = 23 Dec 2026, `guardian` = Anitha Sharma, `receiptNo` = sample receiptNo, `school` = Rapolus Demo School, `student` = Arjun Sharma

## fees_reminder

```
Dear {{guardian}}, fees of {{amount}} for {{student}} at {{school}} are overdue since {{date}}. Please pay at the school office or online. Ignore this if you have already paid.
```

Samples: `amount` = Rs 4,500, `date` = 23 Dec 2026, `guardian` = Anitha Sharma, `school` = Rapolus Demo School, `student` = Arjun Sharma

## frontoffice_gate_pass_otp

```
Dear {{guardian}}, the early pickup of {{student}} from {{school}} is approved; {{collector}} may collect. OTP {{otp}}, valid till {{time}}. Share it only with the person collecting.
```

Samples: `collector` = sample collector, `guardian` = Anitha Sharma, `otp` = sample otp, `school` = Rapolus Demo School, `student` = Arjun Sharma, `time` = 10:30 AM

## health_hospital

```
Dear {{guardian}}, {{student}} ({{class}}) was taken from the {{school}} infirmary to hospital at {{time}} ({{complaint}}). Please call the school at once.
```

Samples: `class` = Class 5 A, `complaint` = sample complaint, `guardian` = Anitha Sharma, `school` = Rapolus Demo School, `student` = Arjun Sharma, `time` = 10:30 AM

## health_sent_home

```
Dear {{guardian}}, {{student}} ({{class}}) visited the {{school}} infirmary at {{time}} ({{complaint}}) and is being sent home. Please collect {{student}} or call the school.
```

Samples: `class` = Class 5 A, `complaint` = sample complaint, `guardian` = Anitha Sharma, `school` = Rapolus Demo School, `student` = Arjun Sharma, `time` = 10:30 AM

## homework_assigned

```
Dear {{guardian}}, new {{subject}} homework for {{student}} ({{class}}) at {{school}}: {{title}}. Due on {{date}}.
```

Samples: `class` = Class 5 A, `date` = 23 Dec 2026, `guardian` = Anitha Sharma, `school` = Rapolus Demo School, `student` = Arjun Sharma, `subject` = sample subject, `title` = sample title

## homework_due

```
Dear {{guardian}}, {{student}} ({{class}}) has not yet submitted the {{subject}} homework "{{title}}" due on {{date}} at {{school}}.
```

Samples: `class` = Class 5 A, `date` = 23 Dec 2026, `guardian` = Anitha Sharma, `school` = Rapolus Demo School, `student` = Arjun Sharma, `subject` = sample subject, `title` = sample title

## homework_not_done

```
Dear {{guardian}}, {{student}} ({{class}}) did not do the {{subject}} homework "{{title}}" due on {{date}} at {{school}}. Please help them finish it.
```

Samples: `class` = Class 5 A, `date` = 23 Dec 2026, `guardian` = Anitha Sharma, `school` = Rapolus Demo School, `student` = Arjun Sharma, `subject` = sample subject, `title` = sample title

## hostel_pass_decided

```
Dear {{guardian}}, the {{kind}} of {{student}} from {{hostel}} ({{school}}) for {{dates}} is {{decision}}. {{note}}
```

Samples: `dates` = sample dates, `decision` = sample decision, `guardian` = Anitha Sharma, `hostel` = sample hostel, `kind` = sample kind, `note` = sample note, `school` = Rapolus Demo School, `student` = Arjun Sharma

Note: Meta may refuse a body that starts or ends with a variable; add a word there in the template if it is rejected.

## hostel_roll_call_absent

```
Dear {{guardian}}, {{student}} was not found at {{hostel}} ({{school}}) during the night roll call on {{date}}. Please contact the warden at once.
```

Samples: `date` = 23 Dec 2026, `guardian` = Anitha Sharma, `hostel` = sample hostel, `school` = Rapolus Demo School, `student` = Arjun Sharma

## identity_password_reset

```
{{school}}: your Rapolus password reset code is {{code}}. It works for 15 minutes. Do not share it with anyone, not even school staff. If you did not ask for it, ignore this message.
```

Samples: `code` = sample code, `school` = Rapolus Demo School

Note: Meta may refuse a body that starts or ends with a variable; add a word there in the template if it is rejected.

## lessons_online_test

```
Dear {{guardian}}, a new {{subject}} online test for {{student}} ({{class}}) at {{school}}: {{title}}. It closes on {{date}} at {{time}}.
```

Samples: `class` = Class 5 A, `date` = 23 Dec 2026, `guardian` = Anitha Sharma, `school` = Rapolus Demo School, `student` = Arjun Sharma, `subject` = sample subject, `time` = 10:30 AM, `title` = sample title

## lessons_online_test_student

```
Dear {{student}}, a new {{subject}} online test is ready for you at {{school}}: {{title}}. Take it in the school app before {{date}} at {{time}}.
```

Samples: `date` = 23 Dec 2026, `school` = Rapolus Demo School, `student` = Arjun Sharma, `subject` = sample subject, `time` = 10:30 AM, `title` = sample title

## library_hold_ready

```
Dear {{guardian}}, the library book "{{title}}" that {{student}} reserved at {{school}} is ready to collect until {{date}}.
```

Samples: `date` = 23 Dec 2026, `guardian` = Anitha Sharma, `school` = Rapolus Demo School, `student` = Arjun Sharma, `title` = sample title

## library_overdue

```
Dear {{guardian}}, {{student}} has not yet returned the library book "{{title}}" to {{school}}. It was due on {{date}}. Please return it soon; a fine applies for late days.
```

Samples: `date` = 23 Dec 2026, `guardian` = Anitha Sharma, `school` = Rapolus Demo School, `student` = Arjun Sharma, `title` = sample title

## ptm_reminder

```
Dear {{guardian}}, reminder from {{school}}: your meeting with {{teacher}} about {{student}} is on {{date}} at {{time}}, {{place}}.
```

Samples: `date` = 23 Dec 2026, `guardian` = Anitha Sharma, `place` = sample place, `school` = Rapolus Demo School, `student` = Arjun Sharma, `teacher` = sample teacher, `time` = 10:30 AM

## ptm_reminder_video

```
Dear {{guardian}}, reminder from {{school}}: your video meeting with {{teacher}} about {{student}} is on {{date}} at {{time}}. The link is in the school app.
```

Samples: `date` = 23 Dec 2026, `guardian` = Anitha Sharma, `school` = Rapolus Demo School, `student` = Arjun Sharma, `teacher` = sample teacher, `time` = 10:30 AM

## transport_approaching

```
Dear {{guardian}}, the {{school}} bus ({{route}}) is approaching {{stop}}. Please be ready for {{student}}.
```

Samples: `guardian` = Anitha Sharma, `route` = sample route, `school` = Rapolus Demo School, `stop` = sample stop, `student` = Arjun Sharma

## transport_boarded

```
Dear {{guardian}}, {{student}} boarded the {{school}} bus ({{route}}) at {{stop}} at {{time}}.
```

Samples: `guardian` = Anitha Sharma, `route` = sample route, `school` = Rapolus Demo School, `stop` = sample stop, `student` = Arjun Sharma, `time` = 10:30 AM

## transport_delayed

```
Dear {{guardian}}, the {{school}} bus ({{route}}) for {{student}} is running about {{minutes}} minutes late: {{reason}}.
```

Samples: `guardian` = Anitha Sharma, `minutes` = sample minutes, `reason` = sample reason, `route` = sample route, `school` = Rapolus Demo School, `student` = Arjun Sharma

## transport_dropped

```
Dear {{guardian}}, {{student}} was dropped at {{stop}} by the {{school}} bus ({{route}}) at {{time}}.
```

Samples: `guardian` = Anitha Sharma, `route` = sample route, `school` = Rapolus Demo School, `stop` = sample stop, `student` = Arjun Sharma, `time` = 10:30 AM

## whatsapp_empty

```
{{school}}: Rapolus WhatsApp messages have run out ({{count}} left), so alerts and reminders are no longer going on WhatsApp. Buy a pack of {{pack}} for {{amount}} from Messages in the app.
```

Samples: `amount` = Rs 4,500, `count` = sample count, `pack` = sample pack, `school` = Rapolus Demo School

Note: Meta may refuse a body that starts or ends with a variable; add a word there in the template if it is rejected.

## whatsapp_low

```
{{school}}: only {{count}} Rapolus WhatsApp messages are left. Buy a pack of {{pack}} for {{amount}} from Messages in the app so alerts keep going on WhatsApp.
```

Samples: `amount` = Rs 4,500, `count` = sample count, `pack` = sample pack, `school` = Rapolus Demo School

Note: Meta may refuse a body that starts or ends with a variable; add a word there in the template if it is rejected.

## whatsapp_pack_added

```
{{school}}: thank you. Rapolus received your payment ({{reference}}) and added {{count}} WhatsApp messages. The balance is now {{balance}}.
```

Samples: `balance` = Rs 4,500, `count` = sample count, `reference` = sample reference, `school` = Rapolus Demo School

Note: Meta may refuse a body that starts or ends with a variable; add a word there in the template if it is rejected.
