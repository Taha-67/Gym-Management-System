export const number = label => ({label, kind: 'number'});
export const badge = label => ({label, kind: 'badge'});
export const actionColumn = label => ({label, kind: 'action'});

export function table(columns, rows, {className = '', rowAttributes = () => ''} = {}) {
  const fields = columns.map(column => typeof column === 'string' ? {label:column,kind:'text'} : column);
  return '<div class="table-wrap ' + className + '"><table class="semantic-table"><thead><tr>' +
    fields.map(field => '<th scope="col" class="cell-' + field.kind + '">' + field.label + '</th>').join('') +
    '</tr></thead><tbody>' + (rows.length ? rows.map((row,index) => '<tr' + rowAttributes(index) + '>' +
      row.map((cell,column) => '<td class="cell-' + fields[column].kind + '">' + cell + '</td>').join('') +
      '</tr>').join('') : '<tr><td colspan="' + fields.length + '">No matching records.</td></tr>') +
    '</tbody></table></div>';
}
