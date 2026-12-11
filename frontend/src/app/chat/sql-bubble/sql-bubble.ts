import { Component, Input } from '@angular/core';

@Component({
  selector: 'app-sql-bubble',
  imports: [],
  templateUrl: './sql-bubble.html',
  styleUrl: './sql-bubble.css',
})
export class SqlBubble {

    @Input() sqlCode: string = '';
    isOpen: boolean = false;

    toggleDropdown() {
        this.isOpen = !this.isOpen;
    }
}
