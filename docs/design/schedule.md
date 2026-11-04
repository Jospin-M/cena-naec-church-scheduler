# My Schedule

My Schedule follows the Upcoming/Past tabs and assignment rows from the [Figma draft](https://www.figma.com/design/kRYj6Vwvf1PWp9oblWo56g?node-id=1-20). Home's View all action and the Schedule tab both open it. Tapping event text opens the guarded Event Details route.

Schedule lists distinct published events assigned to the active member in the active team, excluding declined slots. Upcoming shows events that have yet to start, soonest first. Past shows earlier starts, newest first. Each tab keeps its scroll position.

The open menu uses Available, Pending and Unavailable from the draft's closed examples. Upcoming changes save an event-specific declaration for the event's interval. Pending clears that declaration. Past is read-only. Other interval declarations and assignment responses are independent. Changes live in the local app graph and survive tab switches during the process lifetime.

The tabs appear immediately. A slow first read uses the shared transparent ring, and refresh retains previously loaded rows. The Event Details route still uses its heading while its product screen is tracked separately.

![My Schedule on Android](screenshots/chu-33-schedule.png)
