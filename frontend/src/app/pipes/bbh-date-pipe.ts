import { Pipe, PipeTransform } from '@angular/core';

@Pipe({
  name: 'bbhDate'
})
export class BbhDatePipe implements PipeTransform {

  transform(date: Date| null| undefined): string {
      if(!date) return '';
      const actualDate = new Date(date);
      if(isNaN(actualDate.getTime())) return 'Invalid Date';
      const pad = (n: number) => n.toString().padStart(2, '0');
      const mm = pad(actualDate.getMonth() + 1);
      const dd = pad(actualDate.getDate());
      const yyyy = actualDate.getFullYear();
      const hh = pad(actualDate.getHours());
      const min = pad(actualDate.getMinutes());
      return `${mm}/${dd}/${yyyy} ${hh}:${min}`;
  }
}
