Add-Type -AssemblyName System.Windows.Forms
[Windows.Forms.Application]::EnableVisualStyles()
$adb = "$env:APPDATA/Godot/android-sdk/platform-tools/adb.exe"
$port = & $adb forward tcp:0 localabstract:autobox.keyboard
if ($LASTEXITCODE -ne 0) { throw 'Conecte um celular pelo ADB.' }

$form = New-Object Windows.Forms.Form
$form.Text = 'AutoBox | Teclado do PC'
$form.ClientSize = '470,112'
$form.TopMost = $true
$form.StartPosition = 'Manual'
$form.Location = '32,64'
$field = New-Object Windows.Forms.TextBox
$field.SetBounds(12,40,350,28)
$field.MaxLength = 1024
$send = New-Object Windows.Forms.Button
$send.Text = 'Enviar'
$send.SetBounds(370,37,88,28)
$form.AcceptButton = $send
$status = New-Object Windows.Forms.Label
$status.SetBounds(12,12,450,24)
$status.Text = 'Selecione o campo no AutoBox, digite aqui e pressione Enter.'
$mask = New-Object Windows.Forms.CheckBox
$mask.Text = 'Ocultar texto'
$mask.SetBounds(12,72,180,26)
$mask.Add_CheckedChanged({ $field.UseSystemPasswordChar = $mask.Checked })
$form.Controls.AddRange(@($field,$send,$status,$mask))
$send.Add_Click({
    $client = New-Object Net.Sockets.TcpClient
    try {
        $client.ReceiveTimeout = 3000
        $client.Connect('127.0.0.1', [int]$port)
        $stream = $client.GetStream()
        $bytes = [Text.Encoding]::UTF8.GetBytes($field.Text)
        $stream.WriteByte($bytes.Length -shr 8)
        $stream.WriteByte($bytes.Length -band 255)
        $stream.Write($bytes, 0, $bytes.Length)
        if ($stream.ReadByte() -eq 1) {
            $field.Clear()
            $status.Text = 'Enviado. Selecione o próximo campo no AutoBox.'
        } else {
            $status.Text = 'Abra o teclado na página do AutoBox e tente novamente.'
        }
    } catch {
        $status.Text = 'Verifique o USB e abra um campo na página do AutoBox.'
    } finally {
        $client.Dispose()
        $field.Focus()
    }
})
try {
    [void]$form.ShowDialog()
} finally {
    $form.Dispose()
    & $adb forward --remove "tcp:$port"
}
