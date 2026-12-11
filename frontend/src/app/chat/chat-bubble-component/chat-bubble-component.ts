import {Component, Input} from '@angular/core';
import {ResultComponent} from "../../result/result.component";
import {ChatBubble} from "../../model/chat-history-model";
import {BbhDatePipe} from "../../pipes/bbh-date-pipe";
import {SqlBubble} from "../sql-bubble/sql-bubble";
import {FeedbackComponent} from "../../feedback/feedback.component";

@Component({
    selector: 'app-chat-bubble-component',
    templateUrl: './chat-bubble-component.html',
    styleUrl: './chat-bubble-component.css',
    imports: [
        ResultComponent,
        BbhDatePipe,
        SqlBubble,
        FeedbackComponent
    ]
})
export class ChatBubbleComponent {

    @Input()
    msg: ChatBubble = {type: 'user', timestamp: new Date, text: '', dataTable: undefined}

    /**
     * Splits the text on **bold** markers. Odd indexes of the split result are the
     * parts that were wrapped in ** **.
     */
    get textParts(): { text: string; bold: boolean }[] {
        const text = this.msg.text ?? '';
        return text
            .split(/\*\*(.+?)\*\*/g)
            .map((part, i) => ({text: part, bold: i % 2 === 1}))
            .filter(part => part.text !== '');
    }
}
